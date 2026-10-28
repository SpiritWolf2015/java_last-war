package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConstants;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotMoveByPathAction;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotPathRuntimeSupport;
import com.gzc.just.play.last.war.sceneserver.battle.combat.HeroAutoAttackSupport;
import com.gzc.just.play.last.war.sceneserver.battle.combat.HeroSkillChaseSupport;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleWorldLifecycleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroMoveByPathRuntime;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroSkillChaseRuntime;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.effect.StatusEffectManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 单位主流水线系统：集中管理 unit heartbeat、技能推进、状态/移动同步与生命周期扫尾。
 */
public class BattleUnitTickSystem {

    private static final Logger logger = LoggerFactory.getLogger(BattleUnitTickSystem.class);
    private static final long WANT_USE_SKILL_MOVE_REFRESH_MS = 500L;
    private static final long STAND_ATTACK_COOLDOWN_TAIL_MS = 100L;


    private final BattleSession session;
    private final UnitRegistry unitRegistry;
    private final BattleWorldLifecycleService worldLifecycleService;
    private final SkillStateSyncSystem skillStateSyncSystem;
    private final ActionStateSyncSystem actionStateSyncSystem;
    private final MovementSyncSystem movementSyncSystem;

    /** 上一 tick 仍处于冷却中的技能：objGuid -> skillId 集合，用于检测「剩余 CD 由 >0 变为 0」的边沿。 */
    private final Map<Long, Set<Integer>> coolingSkillIdsByUnit = new HashMap<>();

    public BattleUnitTickSystem(BattleSession session,
                                UnitRegistry unitRegistry,
                                BattleWorldLifecycleService worldLifecycleService,
                                SkillStateSyncSystem skillStateSyncSystem,
                                ActionStateSyncSystem actionStateSyncSystem,
                                MovementSyncSystem movementSyncSystem) {
        this.session = session;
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
            logger.error("[BATTLE_TICK] unit heartbeat failed: battleId={} unitId={}",
                    session.getBattleId(),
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
        unit.setNavMap(session.getNavMap());
        unit.onHeartBeat(nowMillis, deltaMillis);

        if (session.getPassiveSkillManager() != null) {
            session.getPassiveSkillManager().triggerHeartBeat(unit, nowMillis);
        }

        unit.heartBeat(nowMillis, (int) deltaMillis);

        StatusEffectManager effects = unitRegistry.getStatusEffectManager(unit.getObjectId());
        if (effects != null) {
            effects.updateEffects(nowMillis, deltaMillis);
        }
    }


    protected void processHeroWantUseSkill(GameUnit unit, long nowMillis) {
        if (!(unit instanceof Hero hero) || hero.isDead() || hero.isDestroyed() || !hero.isActive()) {
            return;
        }

        Long playerGuid = session.resolvePlayerGuidByHeroObjGuid(hero.getObjectId());
        if (playerGuid == null || playerGuid <= 0) {
            return;
        }

        HeroSkillChaseRuntime chase = session.getWantUseSkill(playerGuid);
        if (chase == null) {
            return;
        }

        SkillManager skillManager = session.getSkillManager(hero.getObjectId());
        Skill skill = skillManager != null ? skillManager.ensureSkill(chase.getSkillId()) : null;
        if (!HeroSkillChaseSupport.isSkillRequestAllowed(hero, skill, skillManager, nowMillis)) {
            session.clearWantUseSkill(playerGuid);
            return;
        }
        if (skillManager == null || skillManager.hasOtherRunningSkill(chase.getSkillId())) {
            session.clearWantUseSkill(playerGuid);
            return;
        }


        GameUnit target = session.getUnit(chase.getTargetObjGuid());
        if (target == null || target.isDead() || target.isReliving()) {
            session.clearWantUseSkill(playerGuid);
            return;
        }

        if (HeroSkillChaseSupport.canStartSkillNow(skill, hero, target)) {
            if (hero.isMoving()) {
                hero.stopMove(false);
            }
            boolean started = skillManager.startCastSkill(
                    chase.getSkillId(),
                    target,
                    (float) target.getPosX(),
                    (float) target.getPosY(),
                    (float) target.getPosZ(),
                    nowMillis
            );
            if (started) {
                session.clearWantUseSkill(playerGuid);
                return;
            }
        }

        if (!HeroSkillChaseSupport.shouldEnterWantUseSkill(skill, hero, target)) {
            session.clearWantUseSkill(playerGuid);
            return;
        }

        if (shouldRefreshWantUseSkillMove(hero, chase, target, nowMillis)) {
            hero.moveToPosition(target.getPosX(), target.getPosZ(), hero.getSpeed());
            session.refreshWantUseSkillMoveTarget(playerGuid, target.getPosX(), target.getPosZ(), nowMillis);
        }
    }

    private static boolean shouldRefreshWantUseSkillMove(Hero hero,
                                                         HeroSkillChaseRuntime chase,
                                                         GameUnit target,
                                                         long nowMillis) {
        if (!hero.isMoving()) {
            return true;
        }
        if (nowMillis - chase.getLastMoveIssueTimeMillis() <= WANT_USE_SKILL_MOVE_REFRESH_MS) {
            return false;
        }
        return Double.compare(target.getPosX(), chase.getTargetX()) != 0
                || Double.compare(target.getPosZ(), chase.getTargetZ()) != 0;
    }

    protected void processHeroAutoAttack(GameUnit unit, long nowMillis) {
        if (!(unit instanceof Hero hero) || hero.isDead() || hero.isDestroyed() || !hero.isActive()) {
            return;
        }

        Long playerGuid = session.resolvePlayerGuidByHeroObjGuid(hero.getObjectId());
        if (playerGuid == null || playerGuid <= 0 || session.getAutoAttack(playerGuid) == null) {
            return;
        }

        HeroAutoAttackSupport.processAutoAttack(session, playerGuid, hero, null, null, nowMillis);
    }

    protected void processHeroStandNormalAttack(GameUnit unit, long nowMillis) {
        if (!(unit instanceof Hero hero) || hero.isDead() || hero.isDestroyed() || !hero.isActive()) {
            return;
        }

        Long playerGuid = session.resolvePlayerGuidByHeroObjGuid(hero.getObjectId());
        if (playerGuid == null || playerGuid <= 0) {
            return;
        }
        if (session.isPlayerAi(playerGuid)) {
            session.clearStandAttack(playerGuid);
            return;
        }
        if (session.getAutoAttack(playerGuid) != null || session.getWantUseSkill(playerGuid) != null) {
            session.clearStandAttack(playerGuid);
            return;
        }
        if (hero.isMoving()) {
            return;
        }

        SkillManager skillManager = session.getSkillManager(hero.getObjectId());
        int normalAttackSkillId = HeroAutoAttackSupport.resolveNormalAttackSkillId(session, hero);
        Skill normalAttackSkill = (skillManager != null && normalAttackSkillId > 0)
                ? skillManager.ensureSkill(normalAttackSkillId)
                : null;
        if (skillManager == null || normalAttackSkill == null) {
            session.clearStandAttack(playerGuid);
            return;
        }
        if (normalAttackSkill.isRunning()) {
            if (session.getStandAttack(playerGuid) == null) {
                session.setStandAttack(playerGuid, nowMillis);
            }
            return;
        }
        if (skillManager.hasOtherRunningSkill(normalAttackSkill.getSkillId())) {
            return;
        }

        Long lockedTargetObjGuid = session.getLockedTarget(playerGuid);
        GameUnit target = (lockedTargetObjGuid != null && lockedTargetObjGuid > 0L)
                ? session.getUnit(lockedTargetObjGuid)
                : null;
        if (target == null || target.isDead() || target.isReliving()
                || !GameObjectCamp.isEnemy(hero.getCamp(), target.getCamp())) {
            clearStandAttackOnCooldownTail(playerGuid, normalAttackSkill, nowMillis);
            return;
        }
        if (!HeroSkillChaseSupport.isSkillRequestAllowed(hero, normalAttackSkill, skillManager, nowMillis)) {
            clearStandAttackOnCooldownTail(playerGuid, normalAttackSkill, nowMillis);
            return;
        }
        if (!HeroSkillChaseSupport.canStartSkillNow(normalAttackSkill, hero, target)) {
            clearStandAttackOnCooldownTail(playerGuid, normalAttackSkill, nowMillis);
            return;
        }

        boolean started = skillManager.startCastSkill(
                normalAttackSkill.getSkillId(),
                target,
                (float) target.getPosX(),
                (float) target.getPosY(),
                (float) target.getPosZ(),
                nowMillis
        );
        if (started) {
            session.setStandAttack(playerGuid, nowMillis);
            return;
        }

        clearStandAttackOnCooldownTail(playerGuid, normalAttackSkill, nowMillis);
    }

    private void clearStandAttackOnCooldownTail(long playerGuid, Skill normalAttackSkill, long nowMillis) {
        if (playerGuid <= 0 || normalAttackSkill == null || session.getStandAttack(playerGuid) == null) {
            return;
        }
        if (normalAttackSkill.isRunning()) {
            return;
        }
        if (normalAttackSkill.getRemainingCooldown(nowMillis) <= STAND_ATTACK_COOLDOWN_TAIL_MS) {
            session.clearStandAttack(playerGuid);
        }
    }

    protected void processHeroMoveByPath(GameUnit unit, long nowMillis) {

        if (!(unit instanceof Hero hero) || hero.isDead() || hero.isDestroyed() || !hero.isActive()) {
            return;
        }

        Long playerGuid = session.resolvePlayerGuidByHeroObjGuid(hero.getObjectId());
        if (playerGuid == null || playerGuid <= 0) {
            return;
        }

        HeroMoveByPathRuntime runtime = session.getMoveByPath(playerGuid);
        if (runtime == null) {
            return;
        }

        if (hero.isInSkillSyncState() && hero.getSkillSyncSkillId() == RobotAiConstants.NORMAL_ATTACK_SKILL_ID) {
            session.clearMoveByPath(playerGuid);
            return;
        }

        Position nodePos = RobotPathRuntimeSupport.resolveNodePosition(session, hero, runtime.getPathIndex(), runtime.getNodeIndex());
        if (nodePos == null) {
            session.clearMoveByPath(playerGuid);
            return;
        }

        if (!hero.isMoving()) {
            if (RobotPathRuntimeSupport.hasReachedNode(hero, nodePos)) {
                Integer nextNodeIndex = RobotPathRuntimeSupport.resolveNextNodeIndex(
                        session,
                        hero,
                        runtime.getPathIndex(),
                        runtime.getNodeIndex(),
                        runtime.isForward());
                if (nextNodeIndex == null) {
                    session.clearMoveByPath(playerGuid);
                    return;
                }
                issueMoveByPath(playerGuid, runtime, nextNodeIndex, nowMillis, hero);
                return;
            }
            issueMoveByPath(playerGuid, runtime, runtime.getNodeIndex(), nowMillis, hero);
            return;
        }

        if (!RobotPathRuntimeSupport.hasReachedNode(hero, nodePos)) {
            return;
        }

        Integer nextNodeIndex = RobotPathRuntimeSupport.resolveNextNodeIndex(
                session,
                hero,
                runtime.getPathIndex(),
                runtime.getNodeIndex(),
                runtime.isForward());
        if (nextNodeIndex != null) {
            issueMoveByPath(playerGuid, runtime, nextNodeIndex, nowMillis, hero);
            return;
        }

        session.clearMoveByPath(playerGuid);
        session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskStopMove_VALUE, new byte[0]);
    }

    private void issueMoveByPath(long playerGuid,
                                 HeroMoveByPathRuntime runtime,
                                 int nodeIndex,
                                 long nowMillis,
                                 Hero hero) {
        if (runtime == null || playerGuid <= 0 || hero == null) {
            return;
        }

        Position nextNode = RobotPathRuntimeSupport.resolveNodePosition(session, hero, runtime.getPathIndex(), nodeIndex);
        if (nextNode == null) {
            session.clearMoveByPath(playerGuid);
            return;
        }

        session.setMoveByPath(playerGuid, runtime.getPathIndex(), nodeIndex, runtime.isForward(), nowMillis);
        if (!RobotMoveByPathAction.submitMove(session, playerGuid, nextNode)) {
            session.clearMoveByPath(playerGuid);
        }
    }

    protected void processUnitSkill(GameUnit unit, long nowMillis, long deltaMillis) {
        SkillManager skillManager = unitRegistry.getSkillManager(unit.getObjectId());
        if (skillManager != null) {
            skillManager.heartBeat(nowMillis, (int) deltaMillis);
        }

        if (unit instanceof Hero hero && hero.checkFuryRunTimeout(nowMillis)) {
            session.notifyFuryStateChanged(hero.getObjectId());
            session.notifySkillInfoChanged(hero.getObjectId());
        }

        // CD 到期没有任何其它触发源（技能不在 running，heartBeat 不会推进它），
        // 这里做边沿检测补发一次同步，否则客户端技能图标会一直停在灰态。
        if (unit instanceof Hero && hasSkillCooldownJustExpired(unit.getObjectId(), skillManager, nowMillis)) {
            session.notifySkillInfoChanged(unit.getObjectId());
        }


        skillStateSyncSystem.syncIfNeeded(unit);
    }

    /**
     * 返回 true 表示本次 tick 内有技能的剩余 CD 从 &gt;0 变为 0。
     */
    private boolean hasSkillCooldownJustExpired(long objGuid, SkillManager skillManager, long nowMillis) {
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
