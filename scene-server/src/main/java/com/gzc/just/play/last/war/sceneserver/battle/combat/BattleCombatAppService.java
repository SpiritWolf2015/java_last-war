package com.gzc.just.play.last.war.sceneserver.battle.combat;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import com.gzc.just.play.last.war.sceneserver.ai.HeroAiController;
import com.gzc.just.play.last.war.sceneserver.ai.HeroRobotAiController;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.battle.space.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.target.TargetSelectionService;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleCommandExecutor;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;
import com.gzc.just.play.last.war.sceneserver.skill.SkillState;
import com.gzc.just.play.last.war.sceneserver.skill.SkillType;

/**
 * battle combat 应用服务：负责攻击输入与锁定目标写入的 battle/session 定位与 battle-command 编排。
 */
public class BattleCombatAppService implements InBattleService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleCombatAppService.class);

    @Autowired
    private BattleService battleService;

    @Autowired
    private BattleCommandExecutor battleCommandExecutor;

    @Autowired
    private TargetSelectionService targetSelectionService;

    public void attack(long userId, int skillId) {
        final int sid = skillId;
        battleCommandExecutor.executeInProgressBattle(userId, s -> handleAttackInBattle(s, userId, sid));
    }

    public void lockTarget(long userId, long targetObjGuid) {
        final long tid = Math.max(0L, targetObjGuid);
        battleCommandExecutor.executeInBattle(userId, s -> {
            // 对齐 C++ AskLockTar：先取英雄（取不到按 eEC_NullHero 直接拒绝），
            // 锁定目标与自动普攻运行态都随该英雄的 AI 组件读写
            Hero hero = resolveHero(s, userId);
            if (hero == null) {
                return;
            }
            HeroAiController heroAi = hero.getHeroAi();
            boolean chasingSkill = heroAi.isChasingSkill();
            boolean autoAttacking = heroAi.isAutoAttacking();
            hero.setLockedTargetObjGuid(tid);
            if (chasingSkill && (tid <= 0 || heroAi.getChaseTargetObjGuid() != tid)) {
                heroAi.stopSkillChase();
            }
            if (tid <= 0) {
                heroAi.stopAutoAttack();
            } else if (autoAttacking && heroAi.getAutoAttackTargetObjGuid() != tid) {
                heroAi.startAutoAttack(tid, resolveBattleNow(s));
            }
        });

        if (LOGGER.isDebugEnabled()) {
            LOGGER.debug("[BATTLE_TARGET] userId={} lockTarget={}", userId, tid);
        }
    }

    /**
     * 解析玩家当前控制的英雄单位（对齐 C++ {@code CSSUser::GetHero}）。
     *
     * @param session 战斗
     * @param userId  玩家 guid
     * @return 英雄单位；玩家无英雄、单位非英雄或已移除时返回 null
     */
    private static Hero resolveHero(BattleSession session, long userId) {
        if (session == null || userId <= 0) {
            return null;
        }
        Long heroObjGuid = session.getPlayerHeroObjGuid(userId);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return null;
        }
        GameUnit unit = session.getUnit(heroObjGuid);
        return unit instanceof Hero hero ? hero : null;
    }

    private void handleAttackInBattle(BattleSession session, long userId, int skillId) {
        BattleInfo curBattle = battleService.getUserBattle(userId);
        if (curBattle == null || curBattle.getBattleId() != session.getBattleId()) {
            return;
        }
        if (BattleInfoService.getStatus(curBattle) != BattleState.IN_PROGRESS) {
            return;
        }

        Long attackerObjGuid = session.getPlayerHeroObjGuid(userId);
        if (attackerObjGuid == null || attackerObjGuid <= 0) {
            return;
        }

        GameUnit attacker = session.getUnit(attackerObjGuid);
        stopMoveByPath(attacker);
        if (attacker == null || attacker.isDead()) {
            stopSkillChase(attacker);
            stopAutoAttack(attacker);
            return;
        }
        if (GameUnitService.isUnderControl(attacker) || attacker.isStunned()) {
            stopSkillChase(attacker);
            stopAutoAttack(attacker);
            return;
        }

        if (skillId > 0) {
            handleSkillAttackInBattle(session, userId, attacker, skillId);
            return;
        }

        handleNormalAttackInBattle(session, userId, attacker, resolveBattleNow(session), null, null);
    }

    private void handleSkillAttackInBattle(BattleSession session,
        long userId,
        GameUnit attacker,
        int skillId) {
        SkillManager skillManager = session.getSkillManager(attacker.getObjectId());
        if (skillManager == null) {
            stopSkillChase(attacker);
            return;
        }

        Skill skill = skillManager.ensureSkill(skillId);
        long nowMillis = resolveBattleNow(session);
        if (skill != null && skill.getSkillType() == SkillType.NORMAL_ATTACK) {
            handleNormalAttackInBattle(session, userId, attacker, nowMillis, skillManager, skill);
            return;
        }
        if (!HeroSkillChaseSupport.isSkillRequestAllowed(attacker, skill, skillManager, nowMillis)) {
            if (LOGGER.isDebugEnabled()) {
                LOGGER.debug(
                    "[BATTLE_SKILL] request not allowed: battleId={} userId={} skillId={} remainCdMs={} mp={} needMp={} "
                        + "lockedTarget={} silenced={} blinded={} disarmed={} stunned={} controlled={} otherRunning={}",
                    session.getBattleId(), userId, skillId,
                    skill != null ? skill.getRemainingCooldown(nowMillis) : -1L,
                    attacker.getCurrentMana(),
                    (skill != null && skill.getConfig() != null) ? skill.getConfig().getManaCost() : -1,
                    attacker.getLockedTargetObjGuid(),
                    attacker.isSilenced(), attacker.isBlinded(), attacker.isDisarmed(),
                    attacker.isStunned(), GameUnitService.isUnderControl(attacker),
                    skillManager.hasOtherRunningSkill(skillId));
            }
            stopSkillChase(attacker);
            return;
        }

        SkillRequestResolution resolution = resolveSkillRequestResolution(session, userId, attacker, skill);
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
                    session.getBattleId(), userId, skillId, resolution.targetObjGuid(), runningSkill.getSkillId());
            }
            return;
        }

        stopAutoAttack(attacker);
        if (resolution.targetObjGuid() > 0L) {
            attacker.setLockedTargetObjGuid(resolution.targetObjGuid());
        }

        if (resolution.enemyTarget()) {
            if (HeroSkillChaseSupport.canStartSkillNow(skill, attacker, resolution.target())) {
                boolean started = tryStartCastSkill(session, attacker, resolution.targetObjGuid(), skillId,
                    resolution.target(), nowMillis);
                stopSkillChase(attacker);
                if (!started && LOGGER.isDebugEnabled()) {
                    LOGGER.debug(
                        "[BATTLE_SKILL] start failed after enemy target resolved: battleId={} userId={} skillId={} target={}",
                        session.getBattleId(), userId, skillId, resolution.targetObjGuid());
                }
                return;
            }

            if (HeroSkillChaseSupport.shouldEnterWantUseSkill(skill, attacker, resolution.target())) {
                rememberWantUseSkill(session, userId, attacker, skillId, resolution.targetObjGuid(),
                    resolution.target(), nowMillis);
                return;
            }

            stopSkillChase(attacker);
            return;
        }

        stopStandAttack(attacker);
        boolean started =
            tryStartCastSkill(session, attacker, resolution.targetObjGuid(), skillId, resolution.target(), nowMillis);
        stopSkillChase(attacker);

        if (!started && LOGGER.isDebugEnabled()) {
            LOGGER.debug("[BATTLE_SKILL] direct start failed: battleId={} userId={} skillId={} target={}",
                session.getBattleId(), userId, skillId, resolution.targetObjGuid());
        }
    }

    private void handleNormalAttackInBattle(BattleSession session,
        long userId,
        GameUnit attacker,
        long nowMillis,
        SkillManager skillManager,
        Skill normalAttackSkill) {
        long targetObjGuid = targetSelectionService.resolveAttackTargetObjGuid(
            session, session, session, attacker, userId);
        if (targetObjGuid <= 0) {
            if (LOGGER.isDebugEnabled()) {
                LOGGER.debug("[BATTLE_NORMAL_ATK] no attack target: battleId={} userId={} attacker={} lockedTarget={}",
                    session.getBattleId(), userId, attacker.getObjectId(), session.getLockedTarget(userId));
            }
            stopSkillChase(attacker);
            stopAutoAttack(attacker);
            return;
        }

        GameUnit target = session.getUnit(targetObjGuid);
        if (target == null || target.isDead() || target.isReliving()) {
            if (LOGGER.isDebugEnabled()) {
                LOGGER.debug("[BATTLE_NORMAL_ATK] target not attackable: battleId={} userId={} attacker={} target={} "
                    + "targetMissing={} targetDead={} targetReliving={}",
                    session.getBattleId(), userId, attacker.getObjectId(), targetObjGuid,
                    target == null, target != null && target.isDead(), target != null && target.isReliving());
            }
            stopSkillChase(attacker);
            stopAutoAttack(attacker);
            return;
        }
        if (!CampRelationService.isEnemy(attacker.getCamp(), target.getCamp())) {
            if (LOGGER.isDebugEnabled()) {
                LOGGER.debug("[BATTLE_NORMAL_ATK] target is not enemy: battleId={} userId={} attacker={} target={} "
                    + "attackerCamp={} targetCamp={}",
                    session.getBattleId(), userId, attacker.getObjectId(), targetObjGuid,
                    attacker.getCamp(), target.getCamp());
            }
            stopSkillChase(attacker);
            stopAutoAttack(attacker);
            return;
        }

        attacker.setLockedTargetObjGuid(targetObjGuid);
        stopStandAttack(attacker);
        startAutoAttack(attacker, targetObjGuid, nowMillis);
        stopSkillChase(attacker);

        HeroAutoAttackSupport.processAutoAttack(session, session, attacker, skillManager, normalAttackSkill, nowMillis);
    }

    private SkillRequestResolution resolveSkillRequestResolution(BattleSession session,
        long userId,
        GameUnit attacker,
        Skill skill) {
        if (session == null || attacker == null || skill == null) {
            return SkillRequestResolution.invalid();
        }

        SkillConfig cfg = skill.getConfig();
        if (cfg == null) {
            return SkillRequestResolution.invalid();
        }

        SkillConfig.ReleaseWay releaseWay = cfg.getReleaseWay();
        SkillConfig.SkillTargetCate targetCate = cfg.getEffectiveSkillTargetCate();

        if (releaseWay == SkillConfig.ReleaseWay.NO_TARGET) {
            return SkillRequestResolution.direct(null, 0L);
        }

        Long lockedTargetObjGuid = session.getLockedTarget(userId);
        if (lockedTargetObjGuid != null && lockedTargetObjGuid > 0L) {
            GameUnit lockedTarget = session.getUnit(lockedTargetObjGuid);
            if (isAliveAndTargetAllowed(cfg, attacker, lockedTarget)) {
                return SkillRequestResolution.of(lockedTarget, lockedTargetObjGuid,
                    CampRelationService.isEnemy(attacker.getCamp(), lockedTarget.getCamp()));
            }
        }

        if (isSelfPreferredTarget(cfg, targetCate) && isAliveAndTargetAllowed(cfg, attacker, attacker)) {
            return SkillRequestResolution.of(attacker, attacker.getObjectId(), false);
        }

        if (releaseWay == SkillConfig.ReleaseWay.LEGACY && !cfg.isRequiresTarget()) {
            return SkillRequestResolution.direct(null, 0L);
        }

        if (shouldAutoResolveEnemyTarget(cfg, releaseWay)) {
            long enemyTargetObjGuid = targetSelectionService.resolveAttackTargetObjGuid(
                session, session, session, attacker, userId);
            GameUnit enemyTarget = enemyTargetObjGuid > 0L ? session.getUnit(enemyTargetObjGuid) : null;
            if (enemyTarget != null
                && isAliveAndTargetAllowed(cfg, attacker, enemyTarget)
                && CampRelationService.isEnemy(attacker.getCamp(), enemyTarget.getCamp())) {
                return SkillRequestResolution.of(enemyTarget, enemyTargetObjGuid, true);
            }
        }

        if (canStartWithoutTarget(cfg, releaseWay)) {
            return SkillRequestResolution.direct(null, 0L);
        }

        return SkillRequestResolution.invalid();
    }

    private boolean isAliveAndTargetAllowed(SkillConfig cfg, GameUnit attacker, GameUnit target) {
        return cfg != null
            && attacker != null
            && target != null
            && !target.isDead()
            && !target.isReliving()
            && cfg.isTargetAllowed(attacker, target);
    }

    private boolean isSelfPreferredTarget(SkillConfig cfg, SkillConfig.SkillTargetCate targetCate) {
        if (cfg == null) {
            return false;
        }
        if (targetCate == SkillConfig.SkillTargetCate.SELF) {
            return true;
        }
        return cfg.isCanTargetSelf() && !cfg.isCanTargetEnemy() && !cfg.isCanTargetAlly();
    }

    private boolean shouldAutoResolveEnemyTarget(SkillConfig cfg, SkillConfig.ReleaseWay releaseWay) {
        if (cfg == null || !cfg.isCanTargetEnemy()) {
            return false;
        }
        return cfg.isRequiresTarget()
            || releaseWay == SkillConfig.ReleaseWay.NEED_TARGET
            || releaseWay == SkillConfig.ReleaseWay.NEED_TARGET_NO_TURN
            || releaseWay == SkillConfig.ReleaseWay.AUTO;
    }

    private boolean canStartWithoutTarget(SkillConfig cfg, SkillConfig.ReleaseWay releaseWay) {
        if (cfg == null) {
            return false;
        }
        if (releaseWay == SkillConfig.ReleaseWay.NO_TARGET) {
            return true;
        }
        if (releaseWay == SkillConfig.ReleaseWay.LEGACY) {
            return !cfg.isRequiresTarget();
        }
        // 对齐 C++ SSSkill.cpp:80-84：AUTO 档即使没有锁定目标也不判失败，
        // 带 NULL 目标继续释放（SetSkillDir:178-193 会退回施法者当前朝向）。
        return releaseWay == SkillConfig.ReleaseWay.AUTO;
    }

    private void rememberWantUseSkill(BattleSession session,
        long userId,
        GameUnit attacker,
        int skillId,
        long targetObjGuid,
        GameUnit target,
        long nowMillis) {
        startSkillChase(attacker, skillId, targetObjGuid, target.getPosX(), target.getPosZ(), nowMillis);
        GameUnitService.getMovementAccess(attacker).moveToPosition(attacker, target.getPosX(), target.getPosZ(),
            GameUnitService.getSpeed(attacker));
    }

    /**
     * 返回单位的英雄 AI 组件（对齐 C++ {@code CSSAI_Hero}）。
     *
     * @param unit 战斗单位
     * @return 英雄 AI 组件；单位不是英雄时为 null
     */
    private static HeroAiController heroAiOf(GameUnit unit) {
        return unit instanceof Hero hero ? hero.getHeroAi() : null;
    }

    /** 退出追击施法（对齐 C++ {@code StopWantUseSkill}）；单位不是英雄时为 no-op。 */
    private static void stopSkillChase(GameUnit unit) {
        HeroAiController heroAi = heroAiOf(unit);
        if (heroAi != null) {
            heroAi.stopSkillChase();
        }
    }

    /** 退出自动普攻（对齐 C++ {@code m_ifAutoAttack = FALSE}）；单位不是英雄时为 no-op。 */
    private static void stopAutoAttack(GameUnit unit) {
        HeroAiController heroAi = heroAiOf(unit);
        if (heroAi != null) {
            heroAi.stopAutoAttack();
        }
    }

    /** 退出站立普攻尾窗（对齐 C++ {@code m_ifStandAttack = FALSE}）；单位不是英雄时为 no-op。 */
    private static void stopStandAttack(GameUnit unit) {
        HeroAiController heroAi = heroAiOf(unit);
        if (heroAi != null) {
            heroAi.stopStandAttack();
        }
    }

    /**
     * 退出按路径移动（对齐 C++ {@code m_bIfMoveByPath = FALSE}）。
     *
     * <p>按路径移动只挂在机器人 AI 组件上，非机器人英雄为 no-op——这与经由 battle 侧
     * 清除的效果一致：没有机器人组件就等于没有该状态可清。
     */
    private static void stopMoveByPath(GameUnit unit) {
        HeroAiController heroAi = heroAiOf(unit);
        if (heroAi instanceof HeroRobotAiController robotAi) {
            robotAi.stopMoveByPath();
        }
    }

    /** 进入自动普攻（对齐 C++ {@code AskStartAutoAttack}）；单位不是英雄时为 no-op。 */
    private static void startAutoAttack(GameUnit unit, long targetObjGuid, long nowMillis) {
        HeroAiController heroAi = heroAiOf(unit);
        if (heroAi != null) {
            heroAi.startAutoAttack(targetObjGuid, nowMillis);
        }
    }

    /** 进入追击施法（对齐 C++ {@code m_pWantUseSkill} 赋值）；单位不是英雄时为 no-op。 */
    private static void startSkillChase(GameUnit unit,
        int skillId,
        long targetObjGuid,
        double targetX,
        double targetZ,
        long nowMillis) {
        HeroAiController heroAi = heroAiOf(unit);
        if (heroAi != null) {
            heroAi.startSkillChase(skillId, targetObjGuid, targetX, targetZ, nowMillis);
        }
    }

    private long resolveBattleNow(BattleSession session) {
        long battleNow = session != null ? session.getCurrentBattleTimeMillis() : 0L;
        return battleNow > 0L ? battleNow : System.currentTimeMillis();
    }

    private boolean tryStartCastSkill(BattleSession session,
        GameUnit attacker,
        long targetObjGuid,
        int skillId,
        GameUnit target,
        long currentTime) {
        if (session == null || attacker == null) {
            return false;
        }

        try {
            SkillManager skillManager = session.getSkillManager(attacker.getObjectId());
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
                session.getBattleId(), attacker.getObjectId(), targetObjGuid, skillId, e);
            return false;
        }
    }

    private static final class SkillRequestResolution {
        private final GameUnit target;

        private final long targetObjGuid;

        private final boolean enemyTarget;

        private final boolean valid;

        private SkillRequestResolution(GameUnit target, long targetObjGuid, boolean enemyTarget, boolean valid) {
            this.target = target;
            this.targetObjGuid = targetObjGuid;
            this.enemyTarget = enemyTarget;
            this.valid = valid;
        }

        private static SkillRequestResolution of(GameUnit target, long targetObjGuid, boolean enemyTarget) {
            return new SkillRequestResolution(target, targetObjGuid, enemyTarget, true);
        }

        private static SkillRequestResolution direct(GameUnit target, long targetObjGuid) {
            return new SkillRequestResolution(target, targetObjGuid, false, true);
        }

        private static SkillRequestResolution invalid() {
            return new SkillRequestResolution(null, 0L, false, false);
        }

        private GameUnit target() {
            return target;
        }

        private long targetObjGuid() {
            return targetObjGuid;
        }

        private boolean enemyTarget() {
            return enemyTarget;
        }

        private boolean valid() {
            return valid;
        }
    }
}
