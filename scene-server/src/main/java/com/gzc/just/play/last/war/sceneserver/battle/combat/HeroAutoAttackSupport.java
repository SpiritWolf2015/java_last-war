package com.gzc.just.play.last.war.sceneserver.battle.combat;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroAutoAttackRuntime;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillManager;

/**
 * Hero 自动普攻执行器公共逻辑。
 * <p>
 * 在 Java 侧以 battle tick 方式承接 C++ `AskStartAutoAttack + AttackHeartBeat` 的最小闭环：
 * - `Pursue`：超距时以 500ms 节流刷新追击目标点；
 * - `UseSkill`：进入普攻距离后停移，并在普攻技能可起手时交给 `SkillManager.startCastSkill(...)`。
 */
public final class HeroAutoAttackSupport {

    public static final int NORMAL_ATTACK_SKILL_ID = 1001;
    public static final long AUTO_ATTACK_MOVE_REFRESH_MS = 500L;

    private HeroAutoAttackSupport() {
    }

    public static void processAutoAttack(BattleSession session,
                                         long playerGuid,
                                         GameUnit attacker,
                                         SkillManager skillManager,
                                         Skill normalAttackSkill,
                                         long nowMillis) {
        if (session == null || playerGuid <= 0 || attacker == null) {
            return;
        }

        HeroAutoAttackRuntime runtime = session.getAutoAttack(playerGuid);
        if (runtime == null) {
            return;
        }

        SkillManager effectiveSkillManager = skillManager != null ? skillManager : session.getSkillManager(attacker.getObjectId());
        Skill effectiveNormalAttackSkill = normalAttackSkill != null
                ? normalAttackSkill
                : (effectiveSkillManager != null ? effectiveSkillManager.ensureSkill(NORMAL_ATTACK_SKILL_ID) : null);
        if (effectiveSkillManager == null || effectiveNormalAttackSkill == null
                || !isAutoAttackAllowed(attacker, effectiveSkillManager, effectiveNormalAttackSkill)) {
            clearAutoAttack(session, playerGuid, attacker);
            return;
        }


        GameUnit target = resolveCurrentTarget(session, playerGuid, attacker, runtime, nowMillis);
        if (target == null) {
            clearAutoAttack(session, playerGuid, attacker);
            return;
        }

        if (HeroSkillChaseSupport.canStartSkillNow(effectiveNormalAttackSkill, attacker, target)) {
            runtime.enterUseSkill();
            if (attacker.isMoving()) {
                attacker.stopMove(false);
            }
            if (!effectiveNormalAttackSkill.isRunning() && effectiveNormalAttackSkill.canCast(nowMillis, attacker.getCurrentMana())) {
                effectiveSkillManager.startCastSkill(
                        NORMAL_ATTACK_SKILL_ID,
                        target,
                        (float) target.getPosX(),
                        (float) target.getPosY(),
                        (float) target.getPosZ(),
                        nowMillis
                );
            }
            return;
        }

        runtime.enterPursue(target.getPosX(), target.getPosZ());
        if (shouldRefreshPursueMove(attacker, runtime, target, nowMillis)) {
            attacker.moveToPosition(target.getPosX(), target.getPosZ(), attacker.getSpeed());
            runtime.markMoveIssued(target.getPosX(), target.getPosZ(), nowMillis);
        }
    }

    private static boolean isAutoAttackAllowed(GameUnit attacker,
                                               SkillManager skillManager,
                                               Skill normalAttackSkill) {
        if (attacker == null || skillManager == null || normalAttackSkill == null || attacker.isDead()) {
            return false;
        }
        if (attacker.isUnderControl() || attacker.isStunned() || attacker.isRooted()) {
            return false;
        }
        if (attacker.isBlinded() || attacker.isDisarmed()) {
            return false;
        }
        return !skillManager.hasOtherRunningSkill(NORMAL_ATTACK_SKILL_ID);
    }

    private static GameUnit resolveCurrentTarget(BattleSession session,
                                                 long playerGuid,
                                                 GameUnit attacker,
                                                 HeroAutoAttackRuntime runtime,
                                                 long nowMillis) {
        if (session == null || attacker == null || runtime == null) {
            return null;
        }

        Long lockedTargetObjGuid = session.getLockedTarget(playerGuid);
        long desiredTargetObjGuid = runtime.getTargetObjGuid();
        if (lockedTargetObjGuid != null && lockedTargetObjGuid > 0L) {
            desiredTargetObjGuid = lockedTargetObjGuid;
        }

        if (desiredTargetObjGuid <= 0L) {
            return null;
        }

        GameUnit target = session.getUnit(desiredTargetObjGuid);
        if (target == null || target.isDead() || target.isReliving() || !GameObjectCamp.isEnemy(attacker.getCamp(), target.getCamp())) {
            return null;
        }

        if (desiredTargetObjGuid != runtime.getTargetObjGuid()) {
            runtime.retarget(desiredTargetObjGuid, nowMillis);
        }
        return target;
    }

    private static boolean shouldRefreshPursueMove(GameUnit attacker,
                                                   HeroAutoAttackRuntime runtime,
                                                   GameUnit target,
                                                   long nowMillis) {
        if (attacker == null || runtime == null || target == null) {
            return false;
        }
        if (!attacker.isMoving()) {
            return true;
        }
        if (nowMillis - runtime.getLastMoveIssueTimeMillis() <= AUTO_ATTACK_MOVE_REFRESH_MS) {
            return false;
        }
        return Double.compare(target.getPosX(), runtime.getTargetX()) != 0
                || Double.compare(target.getPosZ(), runtime.getTargetZ()) != 0;
    }

    private static void clearAutoAttack(BattleSession session, long playerGuid, GameUnit attacker) {
        session.clearAutoAttack(playerGuid);
        if (attacker != null && attacker.isMoving()) {
            attacker.stopMove(false);
        }
    }
}
