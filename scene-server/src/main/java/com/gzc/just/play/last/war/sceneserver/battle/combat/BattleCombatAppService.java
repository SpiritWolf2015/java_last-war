package com.gzc.just.play.last.war.sceneserver.battle.combat;

import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.ai.HeroAiState;
import com.gzc.just.play.last.war.sceneserver.ai.HeroRobotAiState;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroAiStateService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroAutoAttackService;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroSkillChaseService;
import com.gzc.just.play.last.war.sceneserver.battle.target.TargetSelectionService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.config.ReleaseWay;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillTargetCate;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;
import com.gzc.just.play.last.war.sceneserver.skill.SkillState;
import com.gzc.just.play.last.war.sceneserver.skill.SkillType;

/**
 * battle combat 应用服务：由每场战斗对象图持有，负责攻击输入与锁定目标写入的业务编排。
 */
@BattleScope
public class BattleCombatAppService implements InBattleService {

    private final GameUnitQueryService gameUnitQueryService;

    private final GameUnitWriteDao gameUnitWriteDao;

    private final HeroAiStateService heroAiStateService;

    private final BattleInfoService battleInfoService;

    private final CampRelationService campRelationService;

    private final HeroAutoAttackService heroAutoAttackService;

    private final HeroSkillChaseService heroSkillChaseService;

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleCombatAppService.class);

    private final BattleService battleService;

    /** 单位能力发布承载者：由 provideCapabilityBundle 桥接注入。 */
    private final BattleCapabilityBundle capabilityBundle;

    private final TargetSelectionService targetSelectionService;

    /** 由每场战斗对象图构造注入进程级服务、本场能力承载者与子域 service / dao。 */
    @Inject
    public BattleCombatAppService(BattleService battleService, BattleCapabilityBundle capabilityBundle,
        GameUnitQueryService gameUnitQueryService, GameUnitWriteDao gameUnitWriteDao,
        HeroAiStateService heroAiStateService, BattleInfoService battleInfoService,
        CampRelationService campRelationService, HeroAutoAttackService heroAutoAttackService,
        HeroSkillChaseService heroSkillChaseService, TargetSelectionService targetSelectionService) {
        this.battleService = battleService;
        this.capabilityBundle = capabilityBundle;
        this.gameUnitQueryService = gameUnitQueryService;
        this.gameUnitWriteDao = gameUnitWriteDao;
        this.heroAiStateService = heroAiStateService;
        this.battleInfoService = battleInfoService;
        this.campRelationService = campRelationService;
        this.heroAutoAttackService = heroAutoAttackService;
        this.heroSkillChaseService = heroSkillChaseService;
        this.targetSelectionService = targetSelectionService;
    }

    public void attack(long userId, int skillId) {
        final int sid = skillId;
        handleAttackInBattle(userId, sid);
    }

    public void lockTarget(long userId, long targetObjGuid) {
        final long tid = Math.max(0L, targetObjGuid);
        runLockTarget(userId, tid);

        if (LOGGER.isDebugEnabled()) {
            LOGGER.debug("[BATTLE_TARGET] userId={} lockTarget={}", userId, tid);
        }
    }

    /**
     * 解析玩家当前控制的英雄单位（对齐 C++ {@code CSSUser::GetHero}）。
     *
     * @param userId  玩家 guid
     * @return 英雄单位；玩家无英雄、单位非英雄或已移除时返回 null
     */
    private Hero resolveHero(long userId) {
        if (userId <= 0) {
            return null;
        }
        Long heroObjGuid = capabilityBundle.getPlayerHeroObjGuid(userId);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return null;
        }
        GameUnit unit = capabilityBundle.getUnit(heroObjGuid);
        return unit instanceof Hero hero ? hero : null;
    }

    void handleAttackInBattle(long userId, int skillId) {
        BattleInfo curBattle = battleService.getUserBattle(userId);
        if (curBattle == null || curBattle.getBattleId() != capabilityBundle.getBattleId()) {
            return;
        }
        if (battleInfoService.getStatus(curBattle) != BattleState.IN_PROGRESS) {
            return;
        }

        Long attackerObjGuid = capabilityBundle.getPlayerHeroObjGuid(userId);
        if (attackerObjGuid == null || attackerObjGuid <= 0) {
            return;
        }

        GameUnit attacker = capabilityBundle.getUnit(attackerObjGuid);
        stopMoveByPath(attacker);
        if (attacker == null || attacker.isDead()) {
            stopSkillChase(attacker);
            stopAutoAttack(attacker);
            return;
        }
        if (gameUnitQueryService.isUnderControl(attacker) || attacker.isStunned()) {
            stopSkillChase(attacker);
            stopAutoAttack(attacker);
            return;
        }

        if (skillId > 0) {
            handleSkillAttackInBattle(userId, attacker, skillId);
            return;
        }

        handleNormalAttackInBattle(userId, attacker, resolveBattleNow(), null, null);
    }

    private void handleSkillAttackInBattle(
        long userId,
        GameUnit attacker,
        int skillId) {
        SkillManager skillManager = capabilityBundle.getSkillManager(attacker.getObjectId());
        if (skillManager == null) {
            stopSkillChase(attacker);
            return;
        }

        Skill skill = skillManager.ensureSkill(skillId);
        long nowMillis = resolveBattleNow();
        if (skill != null && skill.getSkillType() == SkillType.NORMAL_ATTACK) {
            handleNormalAttackInBattle(userId, attacker, nowMillis, skillManager, skill);
            return;
        }
        if (!heroSkillChaseService.isSkillRequestAllowed(attacker, skill, skillManager, nowMillis)) {
            if (LOGGER.isDebugEnabled()) {
                LOGGER.debug(
                    "[BATTLE_SKILL] request not allowed: battleId={} userId={} skillId={} remainCdMs={} mp={} needMp={} "
                        + "lockedTarget={} silenced={} blinded={} disarmed={} stunned={} controlled={} otherRunning={}",
                    capabilityBundle.getBattleId(), userId, skillId,
                    skill != null ? skill.getRemainingCooldown(nowMillis) : -1L,
                    attacker.getCurrentMana(),
                    (skill != null && skill.getConfig() != null) ? skill.getConfig().getManaCost() : -1,
                    attacker.getLockedTargetObjGuid(),
                    attacker.isSilenced(), attacker.isBlinded(), attacker.isDisarmed(),
                    attacker.isStunned(), gameUnitQueryService.isUnderControl(attacker),
                    skillManager.hasOtherRunningSkill(skillId));
            }
            stopSkillChase(attacker);
            return;
        }

        SkillRequestResolution resolution = resolveSkillRequestResolution(userId, attacker, skill);
        if (!resolution.valid()) {
            stopSkillChase(attacker);
            return;
        }

        // 对齐 C++ CSSAI_Hero::AskUseSkill（SSAI_Hero.cpp:219-222）：当前技能处于前摇/引导时排队，
        // 等它结束后由 SkillManager.heartBeat 自动施放，SHALL NOT 丢弃本次请求。
        Skill runningSkill = skillManager.getRunningSkill();
        if (runningSkill != null
            && (runningSkill.getState() == SkillState.PREPARING || runningSkill.getState() == SkillState.USING)) {
            skillManager.setNextSkill(skillId, resolution.targetObjGuid());
            if (LOGGER.isDebugEnabled()) {
                LOGGER.debug("[BATTLE_SKILL] queued: battleId={} userId={} skillId={} target={} runningSkillId={}",
                    capabilityBundle.getBattleId(), userId, skillId, resolution.targetObjGuid(),
                        runningSkill.getSkillId());
            }
            return;
        }

        stopAutoAttack(attacker);
        if (resolution.targetObjGuid() > 0L) {
            gameUnitWriteDao.setLockedTargetObjGuid(attacker, resolution.targetObjGuid());
        }

        if (resolution.enemyTarget()) {
            if (heroSkillChaseService.canStartSkillNow(skill, attacker, resolution.target())) {
                boolean started = tryStartCastSkill(attacker, resolution.targetObjGuid(), skillId,
                    resolution.target(), nowMillis);
                stopSkillChase(attacker);
                if (!started && LOGGER.isDebugEnabled()) {
                    LOGGER.debug(
                        "[BATTLE_SKILL] start failed after enemy target resolved: battleId={} userId={} skillId={} target={}",
                        capabilityBundle.getBattleId(), userId, skillId, resolution.targetObjGuid());
                }
                return;
            }

            if (heroSkillChaseService.shouldEnterWantUseSkill(skill, attacker, resolution.target())) {
                rememberWantUseSkill(userId, attacker, skillId, resolution.targetObjGuid(),
                    resolution.target(), nowMillis);
                return;
            }

            stopSkillChase(attacker);
            return;
        }

        stopStandAttack(attacker);
        boolean started =
            tryStartCastSkill(attacker, resolution.targetObjGuid(), skillId, resolution.target(), nowMillis);
        stopSkillChase(attacker);

        if (!started && LOGGER.isDebugEnabled()) {
            LOGGER.debug("[BATTLE_SKILL] direct start failed: battleId={} userId={} skillId={} target={}",
                capabilityBundle.getBattleId(), userId, skillId, resolution.targetObjGuid());
        }
    }

    private void handleNormalAttackInBattle(
        long userId,
        GameUnit attacker,
        long nowMillis,
        SkillManager skillManager,
        Skill normalAttackSkill) {
        long targetObjGuid = targetSelectionService.resolveAttackTargetObjGuid(
            capabilityBundle, capabilityBundle,
            capabilityBundle, attacker, userId);
        if (targetObjGuid <= 0) {
            if (LOGGER.isDebugEnabled()) {
                LOGGER.debug("[BATTLE_NORMAL_ATK] no attack target: battleId={} userId={} attacker={} lockedTarget={}",
                    capabilityBundle.getBattleId(), userId, attacker.getObjectId(),
                        capabilityBundle.getLockedTarget(userId));
            }
            stopSkillChase(attacker);
            stopAutoAttack(attacker);
            return;
        }

        GameUnit target = capabilityBundle.getUnit(targetObjGuid);
        if (target == null || target.isDead() || target.isReliving()) {
            if (LOGGER.isDebugEnabled()) {
                LOGGER.debug("[BATTLE_NORMAL_ATK] target not attackable: battleId={} userId={} attacker={} target={} "
                    + "targetMissing={} targetDead={} targetReliving={}",
                    capabilityBundle.getBattleId(), userId, attacker.getObjectId(), targetObjGuid,
                    target == null, target != null && target.isDead(), target != null && target.isReliving());
            }
            stopSkillChase(attacker);
            stopAutoAttack(attacker);
            return;
        }
        if (!campRelationService.isEnemy(attacker.getCamp(), target.getCamp())) {
            if (LOGGER.isDebugEnabled()) {
                LOGGER.debug("[BATTLE_NORMAL_ATK] target is not enemy: battleId={} userId={} attacker={} target={} "
                    + "attackerCamp={} targetCamp={}",
                    capabilityBundle.getBattleId(), userId, attacker.getObjectId(), targetObjGuid,
                    attacker.getCamp(), target.getCamp());
            }
            stopSkillChase(attacker);
            stopAutoAttack(attacker);
            return;
        }

        gameUnitWriteDao.setLockedTargetObjGuid(attacker, targetObjGuid);
        stopStandAttack(attacker);
        startAutoAttack(attacker, targetObjGuid, nowMillis);
        stopSkillChase(attacker);

        heroAutoAttackService.processAutoAttack(capabilityBundle,
            capabilityBundle, attacker, skillManager, normalAttackSkill, nowMillis);
    }

    private SkillRequestResolution of(GameUnit target, long targetObjGuid, boolean enemyTarget) {
        return new SkillRequestResolution(target, targetObjGuid, enemyTarget, true);
    }

    private SkillRequestResolution direct(GameUnit target, long targetObjGuid) {
        return new SkillRequestResolution(target, targetObjGuid, false, true);
    }

    private SkillRequestResolution invalid() {
        return new SkillRequestResolution(null, 0L, false, false);
    }

    private SkillRequestResolution resolveSkillRequestResolution(
        long userId,
        GameUnit attacker,
        Skill skill) {
        if (attacker == null || skill == null) {
            return invalid();
        }

        SkillConfig cfg = skill.getConfig();
        if (cfg == null) {
            return invalid();
        }

        ReleaseWay releaseWay = cfg.getReleaseWay();
        SkillTargetCate targetCate = cfg.getEffectiveSkillTargetCate();

        if (releaseWay == ReleaseWay.NO_TARGET) {
            return direct(null, 0L);
        }

        Long lockedTargetObjGuid = capabilityBundle.getLockedTarget(userId);
        if (lockedTargetObjGuid != null && lockedTargetObjGuid > 0L) {
            GameUnit lockedTarget = capabilityBundle.getUnit(lockedTargetObjGuid);
            if (isAliveAndTargetAllowed(cfg, attacker, lockedTarget)) {
                return of(lockedTarget, lockedTargetObjGuid,
                    campRelationService.isEnemy(attacker.getCamp(), lockedTarget.getCamp()));
            }
        }

        if (isSelfPreferredTarget(cfg, targetCate) && isAliveAndTargetAllowed(cfg, attacker, attacker)) {
            return of(attacker, attacker.getObjectId(), false);
        }

        if (releaseWay == ReleaseWay.LEGACY && !cfg.isRequiresTarget()) {
            return direct(null, 0L);
        }

        if (shouldAutoResolveEnemyTarget(cfg, releaseWay)) {
            long enemyTargetObjGuid = targetSelectionService.resolveAttackTargetObjGuid(
                capabilityBundle, capabilityBundle,
                capabilityBundle, attacker, userId);
            GameUnit enemyTarget = enemyTargetObjGuid > 0L ? capabilityBundle
                .getUnit(enemyTargetObjGuid) : null;
            if (enemyTarget != null
                && isAliveAndTargetAllowed(cfg, attacker, enemyTarget)
                && campRelationService.isEnemy(attacker.getCamp(), enemyTarget.getCamp())) {
                return of(enemyTarget, enemyTargetObjGuid, true);
            }
        }

        if (canStartWithoutTarget(cfg, releaseWay)) {
            return direct(null, 0L);
        }

        return invalid();
    }

    private boolean isAliveAndTargetAllowed(SkillConfig cfg, GameUnit attacker, GameUnit target) {
        return cfg != null
            && attacker != null
            && target != null
            && !target.isDead()
            && !target.isReliving()
            && cfg.isTargetAllowed(attacker, target);
    }

    private boolean isSelfPreferredTarget(SkillConfig cfg, SkillTargetCate targetCate) {
        if (cfg == null) {
            return false;
        }
        if (targetCate == SkillTargetCate.SELF) {
            return true;
        }
        return cfg.isCanTargetSelf() && !cfg.isCanTargetEnemy() && !cfg.isCanTargetAlly();
    }

    private boolean shouldAutoResolveEnemyTarget(SkillConfig cfg, ReleaseWay releaseWay) {
        if (cfg == null || !cfg.isCanTargetEnemy()) {
            return false;
        }
        return cfg.isRequiresTarget()
            || releaseWay == ReleaseWay.NEED_TARGET
            || releaseWay == ReleaseWay.NEED_TARGET_NO_TURN
            || releaseWay == ReleaseWay.AUTO;
    }

    private boolean canStartWithoutTarget(SkillConfig cfg, ReleaseWay releaseWay) {
        if (cfg == null) {
            return false;
        }
        if (releaseWay == ReleaseWay.NO_TARGET) {
            return true;
        }
        if (releaseWay == ReleaseWay.LEGACY) {
            return !cfg.isRequiresTarget();
        }
        // 对齐 C++ SSSkill.cpp:80-84：AUTO 档即使没有锁定目标也不判失败，
        // 带 NULL 目标继续释放（SetSkillDir:178-193 会退回施法者当前朝向）。
        return releaseWay == ReleaseWay.AUTO;
    }

    private void rememberWantUseSkill(
        long userId,
        GameUnit attacker,
        int skillId,
        long targetObjGuid,
        GameUnit target,
        long nowMillis) {
        startSkillChase(attacker, skillId, targetObjGuid, target.getPosX(), target.getPosZ(), nowMillis);
        gameUnitQueryService.getMovementAccess(attacker).moveToPosition(attacker, target.getPosX(), target.getPosZ(),
            gameUnitQueryService.getSpeed(attacker));
    }

    /**
     * 返回单位的英雄 AI 组件（对齐 C++ {@code CSSAI_Hero}）。
     *
     * @param unit 战斗单位
     * @return 英雄 AI 组件；单位不是英雄时为 null
     */
    private HeroAiState heroAiOf(GameUnit unit) {
        return unit instanceof Hero hero ? hero.getHeroAi() : null;
    }

    /** 退出追击施法（对齐 C++ {@code StopWantUseSkill}）；单位不是英雄时为 no-op。 */
    private void stopSkillChase(GameUnit unit) {
        HeroAiState heroAi = heroAiOf(unit);
        if (heroAi != null) {
            heroAiStateService.stopSkillChase(heroAi);
        }
    }

    /** 退出自动普攻（对齐 C++ {@code m_ifAutoAttack = FALSE}）；单位不是英雄时为 no-op。 */
    private void stopAutoAttack(GameUnit unit) {
        HeroAiState heroAi = heroAiOf(unit);
        if (heroAi != null) {
            heroAiStateService.stopAutoAttack(heroAi);
        }
    }

    /** 退出站立普攻尾窗（对齐 C++ {@code m_ifStandAttack = FALSE}）；单位不是英雄时为 no-op。 */
    private void stopStandAttack(GameUnit unit) {
        HeroAiState heroAi = heroAiOf(unit);
        if (heroAi != null) {
            heroAiStateService.stopStandAttack(heroAi);
        }
    }

    /**
     * 退出按路径移动（对齐 C++ {@code m_bIfMoveByPath = FALSE}）。
     *
     * <p>按路径移动只挂在机器人 AI 组件上，非机器人英雄为 no-op——这与经由 battle 侧
     * 清除的效果一致：没有机器人组件就等于没有该状态可清。
     */
    private void stopMoveByPath(GameUnit unit) {
        HeroAiState heroAi = heroAiOf(unit);
        if (heroAi instanceof HeroRobotAiState robotAi) {
            heroAiStateService.stopMoveByPath(robotAi);
        }
    }

    /** 进入自动普攻（对齐 C++ {@code AskStartAutoAttack}）；单位不是英雄时为 no-op。 */
    private void startAutoAttack(GameUnit unit, long targetObjGuid, long nowMillis) {
        HeroAiState heroAi = heroAiOf(unit);
        if (heroAi != null) {
            heroAiStateService.startAutoAttack(heroAi, targetObjGuid, nowMillis);
        }
    }

    /** 进入追击施法（对齐 C++ {@code m_pWantUseSkill} 赋值）；单位不是英雄时为 no-op。 */
    private void startSkillChase(GameUnit unit,
        int skillId,
        long targetObjGuid,
        double targetX,
        double targetZ,
        long nowMillis) {
        HeroAiState heroAi = heroAiOf(unit);
        if (heroAi != null) {
            heroAiStateService.startSkillChase(heroAi, skillId, targetObjGuid, targetX, targetZ, nowMillis);
        }
    }

    private long resolveBattleNow() {
        long battleNow = capabilityBundle.getCurrentBattleTimeMillis();
        return battleNow > 0L ? battleNow : System.currentTimeMillis();
    }

    private boolean tryStartCastSkill(
        GameUnit attacker,
        long targetObjGuid,
        int skillId,
        GameUnit target,
        long currentTime) {
        if (attacker == null) {
            return false;
        }

        try {
            SkillManager skillManager = capabilityBundle.getSkillManager(attacker.getObjectId());
            if (skillManager == null) {
                return false;
            }
            float targetX = target != null ? (float) target.getPosX() : (float) attacker.getPosX();
            float targetY = target != null ? (float) target.getPosY() : (float) attacker.getPosY();
            float targetZ = target != null ? (float) target.getPosZ() : (float) attacker.getPosZ();
            return skillManager.startCastSkill(
                skillId,
                target,
                targetX,
                targetY,
                targetZ,
                currentTime);
        } catch (Exception e) {
            LOGGER.debug("startCastSkill failed: battleId={} attacker={} target={} skillId={}",
                capabilityBundle.getBattleId(), attacker.getObjectId(), targetObjGuid, skillId, e);
            return false;
        }
    }

    private void runLockTarget(long userId, long tid) {
        // 对齐 C++ AskLockTar：先取英雄（取不到按 eEC_NullHero 直接拒绝），
        // 锁定目标与自动普攻运行态都随该英雄的 AI 组件读写
        Hero hero = resolveHero(userId);
        if (hero == null) {
            return;
        }
        HeroAiState heroAi = hero.getHeroAi();
        boolean chasingSkill = heroAi.isChasingSkill();
        boolean autoAttacking = heroAi.isAutoAttacking();
        gameUnitWriteDao.setLockedTargetObjGuid(hero, tid);
        if (chasingSkill && (tid <= 0 || heroAi.getChaseTargetObjGuid() != tid)) {
            heroAiStateService.stopSkillChase(heroAi);
        }
        if (tid <= 0) {
            heroAiStateService.stopAutoAttack(heroAi);
        } else if (autoAttacking && heroAi.getAutoAttackTargetObjGuid() != tid) {
            heroAiStateService.startAutoAttack(heroAi, tid, resolveBattleNow());
        }
    }
}
