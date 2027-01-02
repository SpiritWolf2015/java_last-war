package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.HeroAiState;
import com.gzc.just.play.last.war.sceneserver.ai.HeroRobotAiState;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConstants;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotMoveByPathAction;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleWorldLifecycleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.process.HeroSkillChaseService;
import com.gzc.just.play.last.war.sceneserver.process.UnitSkillManagerAccess;
import com.gzc.just.play.last.war.sceneserver.process.UnitStatusEffectAccess;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;

/**
 * 单位主流水线系统：集中管理 unit heartbeat、技能推进、状态/移动同步与生命周期扫尾。
 */
@BattleScope
public class BattleUnitTickSystem implements InBattleService {

    private final GameUnitQueryService gameUnitQueryService;

    private final GameUnitWriteDao gameUnitWriteDao;

    private final HeroService heroService;

    private final HeroAiStateService heroAiStateService;

    private final CampRelationService campRelationService;

    private final HeroAutoAttackService heroAutoAttackService;

    private final RobotPathRuntimeService robotPathRuntimeService;

    private final HeroSkillChaseService heroSkillChaseService;

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleUnitTickSystem.class);

    private final BattleIdentityAccess identity;

    private final BattleUnitSpaceLookup space;

    private final BattleEffectChainAccess effectChain;

    private final BattleConfigLookup config;

    private final BattleMessageGateway messageGateway;

    private final BattleNotifyGateway notifyGateway;

    private final UnitRegistry unitRegistry;

    private final BattleWorldLifecycleService worldLifecycleService;

    private final SkillStateSyncSystem skillStateSyncSystem;

    private final ActionStateSyncSystem actionStateSyncSystem;

    private final MovementSyncSystem movementSyncSystem;

    /** 上一 tick 仍处于冷却中的技能：objGuid -> skillId 集合，用于检测「剩余 CD 由 >0 变为 0」的边沿。 */
    private final Map<Long, Set<Integer>> coolingSkillIdsByUnit = new HashMap<>();

    @Inject
    public BattleUnitTickSystem(BattleIdentityAccess identity,
        BattleUnitSpaceLookup space,
        BattleEffectChainAccess effectChain,
        BattleConfigLookup config,
        BattleMessageGateway messageGateway,
        BattleNotifyGateway notifyGateway,
        UnitRegistry unitRegistry,
        BattleWorldLifecycleService worldLifecycleService,
        SkillStateSyncSystem skillStateSyncSystem,
        ActionStateSyncSystem actionStateSyncSystem,
                MovementSyncSystem movementSyncSystem, GameUnitQueryService gameUnitQueryService,
            GameUnitWriteDao gameUnitWriteDao, HeroService heroService, HeroAiStateService heroAiStateService,
            CampRelationService campRelationService, HeroAutoAttackService heroAutoAttackService,
            RobotPathRuntimeService robotPathRuntimeService, HeroSkillChaseService heroSkillChaseService) {
        this.gameUnitQueryService = gameUnitQueryService;
        this.gameUnitWriteDao = gameUnitWriteDao;
        this.heroService = heroService;
        this.heroAiStateService = heroAiStateService;
        this.campRelationService = campRelationService;
        this.heroAutoAttackService = heroAutoAttackService;
        this.robotPathRuntimeService = robotPathRuntimeService;
        this.heroSkillChaseService = heroSkillChaseService;
        this.identity = identity;
        this.space = space;
        this.effectChain = effectChain;
        this.config = config;
        this.messageGateway = messageGateway;
        this.notifyGateway = notifyGateway;
        this.unitRegistry = unitRegistry;
        this.worldLifecycleService = worldLifecycleService;
        this.skillStateSyncSystem = skillStateSyncSystem;
        this.actionStateSyncSystem = actionStateSyncSystem;
        this.movementSyncSystem = movementSyncSystem;
    }

    public void tick(long nowMillis, long deltaMillis) {
        List<Long> autoRemoveObjGuids = new ArrayList<>();
        for (GameUnit unit : unitRegistry.getAllUnits()) {
            processUnitSafely(unit, nowMillis, deltaMillis, autoRemoveObjGuids);
        }
        drainAutoRemoveUnits(autoRemoveObjGuids);
    }

    protected void processUnitSafely(GameUnit unit,
        long nowMillis,
        long deltaMillis,
        List<Long> autoRemoveObjGuids) {
        try {
            processUnitTick(unit, nowMillis, deltaMillis, autoRemoveObjGuids);
        } catch (Exception e) {
            LOGGER.error("[BATTLE_TICK] unit heartbeat failed: battleId={} unitId={}",
                identity.getBattleId(),
                unit != null ? unit.getObjectId() : 0,
                e);
        }
    }

    protected void processUnitTick(GameUnit unit,
        long nowMillis,
        long deltaMillis,
        List<Long> autoRemoveObjGuids) {
        if (unit == null) {
            return;
        }
        processUnitHeartbeat(unit, nowMillis, deltaMillis);
        processHeroWantUseSkill(unit, nowMillis);
        processHeroAutoAttack(unit, nowMillis);
        processHeroStandNormalAttack(unit, nowMillis);
        processHeroMoveByPath(unit, nowMillis);
        processUnitSkill(unit, nowMillis, deltaMillis);

        processUnitStateAndMovementSync(unit, nowMillis);
        processUnitLifecycle(unit, nowMillis, autoRemoveObjGuids);
    }

    protected void processUnitHeartbeat(GameUnit unit, long nowMillis, long deltaMillis) {
        gameUnitWriteDao.setNavMap(unit, space.getNavMap());
        gameUnitQueryService.getCombatAccess(unit).onHeartBeat(unit, nowMillis, deltaMillis);

        if (effectChain.getPassiveSkillManager() != null) {
            effectChain.getPassiveSkillManager().triggerHeartBeat(unit, nowMillis);
        }

        gameUnitQueryService.getCombatAccess(unit).heartBeat(unit, nowMillis, (int) deltaMillis);

        UnitStatusEffectAccess effects = unitRegistry.getStatusEffectManager(unit.getObjectId());
        if (effects != null) {
            effects.updateEffects(nowMillis, deltaMillis);
        }
    }

    protected void processHeroWantUseSkill(GameUnit unit, long nowMillis) {
        if (!(unit instanceof Hero hero) || hero.isDead() || hero.isDestroyed() || !hero.isActive()) {
            return;
        }

        HeroAiState heroAi = hero.getHeroAi();
        if (!heroAi.isChasingSkill()) {
            return;
        }

        UnitSkillManagerAccess skillManager = unitRegistry.getSkillManager(hero.getObjectId());
        Skill skill = skillManager != null ? skillManager.ensureSkill(heroAi.getChaseSkillId()) : null;
        if (!heroSkillChaseService.isSkillRequestAllowed(hero, skill, skillManager, nowMillis)) {
            heroAiStateService.stopSkillChase(heroAi);
            return;
        }
        if (skillManager == null || skillManager.hasOtherRunningSkill(heroAi.getChaseSkillId())) {
            heroAiStateService.stopSkillChase(heroAi);
            return;
        }

        GameUnit target = unitRegistry.getUnit(heroAi.getChaseTargetObjGuid());
        if (target == null || target.isDead() || target.isReliving()) {
            heroAiStateService.stopSkillChase(heroAi);
            return;
        }

        if (heroSkillChaseService.canStartSkillNow(skill, hero, target)) {
            if (gameUnitQueryService.isMoving(hero)) {
                gameUnitQueryService.getMovementAccess(hero).stopMove(hero, false);
            }
            boolean started = skillManager.startCastSkill(
                heroAi.getChaseSkillId(),
                target,
                (float) target.getPosX(),
                (float) target.getPosY(),
                (float) target.getPosZ(),
                nowMillis);
            if (started) {
                heroAiStateService.stopSkillChase(heroAi);
                return;
            }
        }

        if (!heroSkillChaseService.shouldEnterWantUseSkill(skill, hero, target)) {
            heroAiStateService.stopSkillChase(heroAi);
            return;
        }

        if (shouldRefreshWantUseSkillMove(hero, heroAi, target, nowMillis)) {
            gameUnitQueryService.getMovementAccess(hero).moveToPosition(hero, target.getPosX(), target.getPosZ(),
                gameUnitQueryService.getSpeed(hero));
            heroAiStateService.refreshSkillChaseMoveTarget(heroAi, target.getPosX(), target.getPosZ(), nowMillis);
        }
    }

    private boolean shouldRefreshWantUseSkillMove(Hero hero,
        HeroAiState heroAi,
        GameUnit target,
        long nowMillis) {
        if (!gameUnitQueryService.isMoving(hero)) {
            return true;
        }
        if (nowMillis - heroAi.getChaseMoveIssueMillis() <= BattleSystemConsts.WANT_USE_SKILL_MOVE_REFRESH_MS) {
            return false;
        }
        return Double.compare(target.getPosX(), heroAi.getChaseTargetX()) != 0
            || Double.compare(target.getPosZ(), heroAi.getChaseTargetZ()) != 0;
    }

    protected void processHeroAutoAttack(GameUnit unit, long nowMillis) {
        if (!(unit instanceof Hero hero) || hero.isDead() || hero.isDestroyed() || !hero.isActive()) {
            return;
        }

        if (!hero.getHeroAi().isAutoAttacking()) {
            return;
        }

        heroAutoAttackService.processAutoAttack(space, config, hero, null, null, nowMillis);
    }

    protected void processHeroStandNormalAttack(GameUnit unit, long nowMillis) {
        if (!(unit instanceof Hero hero) || hero.isDead() || hero.isDestroyed() || !hero.isActive()) {
            return;
        }

        HeroAiState heroAi = hero.getHeroAi();
        if (heroService.isAiControlled(hero)) {
            heroAiStateService.stopStandAttack(heroAi);
            return;
        }
        if (heroAi.isAutoAttacking() || heroAi.isChasingSkill()) {
            heroAiStateService.stopStandAttack(heroAi);
            return;
        }
        if (gameUnitQueryService.isMoving(hero)) {
            return;
        }

        UnitSkillManagerAccess skillManager = unitRegistry.getSkillManager(hero.getObjectId());
        int normalAttackSkillId = heroAutoAttackService.resolveNormalAttackSkillId(config, hero);
        Skill normalAttackSkill = (skillManager != null && normalAttackSkillId > 0)
            ? skillManager.ensureSkill(normalAttackSkillId)
            : null;
        if (skillManager == null || normalAttackSkill == null) {
            heroAiStateService.stopStandAttack(heroAi);
            return;
        }
        if (normalAttackSkill.isRunning()) {
            if (!heroAi.isStandAttacking()) {
                heroAiStateService.enterStandAttack(heroAi, nowMillis);
            }
            return;
        }
        if (skillManager.hasOtherRunningSkill(normalAttackSkill.getSkillId())) {
            return;
        }

        long lockedTargetObjGuid = hero.getLockedTargetObjGuid();
        GameUnit target = lockedTargetObjGuid > 0L ? unitRegistry.getUnit(lockedTargetObjGuid) : null;
        if (target == null || target.isDead() || target.isReliving()
            || !campRelationService.isEnemy(hero.getCamp(), target.getCamp())) {
            clearStandAttackOnCooldownTail(heroAi, normalAttackSkill, nowMillis);
            return;
        }
        if (!heroSkillChaseService.isSkillRequestAllowed(hero, normalAttackSkill, skillManager, nowMillis)) {
            clearStandAttackOnCooldownTail(heroAi, normalAttackSkill, nowMillis);
            return;
        }
        if (!heroSkillChaseService.canStartSkillNow(normalAttackSkill, hero, target)) {
            clearStandAttackOnCooldownTail(heroAi, normalAttackSkill, nowMillis);
            return;
        }

        boolean started = skillManager.startCastSkill(
            normalAttackSkill.getSkillId(),
            target,
            (float) target.getPosX(),
            (float) target.getPosY(),
            (float) target.getPosZ(),
            nowMillis);
        if (started) {
            heroAiStateService.enterStandAttack(heroAi, nowMillis);
            return;
        }

        clearStandAttackOnCooldownTail(heroAi, normalAttackSkill, nowMillis);
    }

    private void clearStandAttackOnCooldownTail(HeroAiState heroAi,
        Skill normalAttackSkill,
        long nowMillis) {
        if (heroAi == null || normalAttackSkill == null || !heroAi.isStandAttacking()) {
            return;
        }
        if (normalAttackSkill.isRunning()) {
            return;
        }
        if (normalAttackSkill.getRemainingCooldown(nowMillis) <= BattleSystemConsts.STAND_ATTACK_COOLDOWN_TAIL_MS) {
            heroAiStateService.stopStandAttack(heroAi);
        }
    }

    protected void processHeroMoveByPath(GameUnit unit, long nowMillis) {

        if (!(unit instanceof Hero hero) || hero.isDead() || hero.isDestroyed() || !hero.isActive()) {
            return;
        }

        // 按路径移动是机器人 AI 状态：非机器人英雄没有该组件，直接跳过
        if (!(hero.getHeroAi() instanceof HeroRobotAiState robotAi)) {
            return;
        }

        if (!robotAi.isMovingByPath()) {
            return;
        }

        if (gameUnitQueryService.isInSkillSyncState(hero)
            && hero.getSkillSyncSkillId() == RobotAiConstants.NORMAL_ATTACK_SKILL_ID) {
            heroAiStateService.stopMoveByPath(robotAi);
            return;
        }

        Position nodePos = robotPathRuntimeService.resolveNodePosition(identity, config, hero,
            robotAi.getPathIndex(), robotAi.getNodeIndex());
        if (nodePos == null) {
            heroAiStateService.stopMoveByPath(robotAi);
            return;
        }

        if (!gameUnitQueryService.isMoving(hero)) {
            if (robotPathRuntimeService.hasReachedNode(hero, nodePos)) {
                Integer nextNodeIndex = robotPathRuntimeService.resolveNextNodeIndex(
                    identity,
                    config,
                    hero,
                    robotAi.getPathIndex(),
                    robotAi.getNodeIndex(),
                    robotAi.isPathForward());
                if (nextNodeIndex == null) {
                    heroAiStateService.stopMoveByPath(robotAi);
                    return;
                }
                issueMoveByPath(robotAi, nextNodeIndex, nowMillis, hero);
                return;
            }
            issueMoveByPath(robotAi, robotAi.getNodeIndex(), nowMillis, hero);
            return;
        }

        if (!robotPathRuntimeService.hasReachedNode(hero, nodePos)) {
            return;
        }

        Integer nextNodeIndex = robotPathRuntimeService.resolveNextNodeIndex(
            identity,
            config,
            hero,
            robotAi.getPathIndex(),
            robotAi.getNodeIndex(),
            robotAi.isPathForward());
        if (nextNodeIndex != null) {
            issueMoveByPath(robotAi, nextNodeIndex, nowMillis, hero);
            return;
        }

        heroAiStateService.stopMoveByPath(robotAi);
        messageGateway.submitMessage(hero.getUserId(), GCToSS.MsgNum.eMsgToGSToSSFromGC_AskStopMove_VALUE, new byte[0]);
    }

    private void issueMoveByPath(HeroRobotAiState robotAi,
        int nodeIndex,
        long nowMillis,
        Hero hero) {
        if (hero == null) {
            return;
        }

        Position nextNode =
            robotPathRuntimeService.resolveNodePosition(identity, config, hero, robotAi.getPathIndex(), nodeIndex);
        if (nextNode == null) {
            heroAiStateService.stopMoveByPath(robotAi);
            return;
        }

        heroAiStateService.startMoveByPath(robotAi, robotAi.getPathIndex(), nodeIndex,
            robotAi.isPathForward(), nowMillis);
        if (!RobotMoveByPathAction.submitMove(messageGateway, hero.getUserId(), nextNode)) {
            heroAiStateService.stopMoveByPath(robotAi);
        }
    }

    protected void processUnitSkill(GameUnit unit, long nowMillis, long deltaMillis) {
        UnitSkillManagerAccess skillManager = unitRegistry.getSkillManager(unit.getObjectId());
        if (skillManager != null) {
            skillManager.heartBeat(nowMillis, (int) deltaMillis);
        }

        if (unit instanceof Hero hero && gameUnitQueryService.getBehaviorAccess(hero).checkFuryRunTimeout(hero,
            nowMillis)) {
            notifyGateway.notifyFuryStateChanged(hero.getObjectId());
            notifyGateway.notifySkillInfoChanged(hero.getObjectId());
        }

        // CD 到期没有任何其它触发源（技能不在 running，heartBeat 不会推进它），
        // 这里做边沿检测补发一次同步，否则客户端技能图标会一直停在灰态。
        if (unit instanceof Hero && hasSkillCooldownJustExpired(unit.getObjectId(), skillManager, nowMillis)) {
            notifyGateway.notifySkillInfoChanged(unit.getObjectId());
        }

        skillStateSyncSystem.syncIfNeeded(unit);
    }

    /**
     * 返回 true 表示本次 tick 内有技能的剩余 CD 从 &gt;0 变为 0。
     */
    private boolean hasSkillCooldownJustExpired(long objGuid, UnitSkillManagerAccess skillManager, long nowMillis) {
        if (skillManager == null) {
            return false;
        }

        Set<Integer> previous = coolingSkillIdsByUnit.remove(objGuid);
        Set<Integer> current = null;
        for (Skill skill : skillManager.getAllSkills()) {
            if (skill == null || skill.getRemainingCooldown(nowMillis) <= 0) {
                continue;
            }
            if (current == null) {
                current = new HashSet<>();
            }
            current.add(skill.getSkillId());
        }

        boolean expired = false;
        if (previous != null) {
            for (Integer skillId : previous) {
                if (skillId != null && (current == null || !current.contains(skillId))) {
                    expired = true;
                    break;
                }
            }
        }

        if (current != null) {
            coolingSkillIdsByUnit.put(objGuid, current);
        }
        return expired;
    }

    protected void processUnitStateAndMovementSync(GameUnit unit, long nowMillis) {
        actionStateSyncSystem.syncIfNeeded(unit);
        movementSyncSystem.syncIfNeeded(unit, nowMillis);
    }

    protected void processUnitLifecycle(GameUnit unit, long nowMillis, List<Long> autoRemoveObjGuids) {
        if (worldLifecycleService.shouldAutoRemoveUnit(unit, nowMillis)) {
            autoRemoveObjGuids.add(unit.getObjectId());
        }
    }

    protected void drainAutoRemoveUnits(List<Long> autoRemoveObjGuids) {
        if (autoRemoveObjGuids == null || autoRemoveObjGuids.isEmpty()) {
            return;
        }
        for (Long objGuid : autoRemoveObjGuids) {
            if (objGuid != null && objGuid > 0) {
                coolingSkillIdsByUnit.remove(objGuid);
                unregisterAutoRemovedUnit(objGuid);
            }
        }
    }

    protected void unregisterAutoRemovedUnit(long objGuid) {
        worldLifecycleService.unregisterUnit(objGuid, "dead/auto-remove");
    }
}
