package com.gzc.just.play.last.war.sceneserver.battle.combat;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroAutoAttackRuntime;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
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

    /**
     * 兜底普攻技能 ID。
     *
     * <p>注意：C++ 配置表（SkillCfg_manager.xml，共 268 条技能）里并不存在 1001 这条配置，
     * 真实普攻技能是按单位配置表解析出来的（见 {@link #resolveNormalAttackSkillId}）。
     * 该常量仅为兼容既有 robot-AI 判定链路保留，战斗主链路不得再直接使用。
     */
    public static final int NORMAL_ATTACK_SKILL_ID = 1001;
    public static final long AUTO_ATTACK_MOVE_REFRESH_MS = 500L;

    private HeroAutoAttackSupport() {
    }

    /**
     * 解析单位的普攻技能 ID（对齐 C++ CSSHero::LoadHeroCfg / CSSNPC::LoadNPCCfg）。
     *
     * <p>C++ 里普攻不是一个全局固定 ID：它遍历单位配置表的 aun32SkillList[]，
     * 取第一个 bIfNomalAttack == TRUE 的技能作为 m_pNormalAttackSkill。
     * Java 侧此前硬编码 1001，而该 ID 在任何配置表里都不存在，ensureSkill(1001) 恒返回 null，
     * 这正是「普攻按钮点了完全没反应」的根因。
     *
     * @return 普攻技能 ID；解析不到返回 0（调用方按「无普攻技能」处理）
     */
    public static int resolveNormalAttackSkillId(BattleSession session, GameUnit unit) {
        if (session == null || unit == null) {
            return 0;
        }
        UnitConfigManager unitConfig = session.getUnitConfig();
        SkillConfigManager skillConfig = session.getSkillConfig();
        if (unitConfig == null || skillConfig == null) {
            return 0;
        }

        int[] slots = null;
        if (unit instanceof Hero hero) {
            slots = unitConfig.getHeroSkillList(hero.getHeroTypeId());
        } else if (unit instanceof NPC) {
            // NPC 走 UnitConfigManager.getConfig(unit)（对齐 C++ CSSNPC::LoadNPCCfg -> aun32SkillList）
            UnitConfigManager.UnitConfig npcCfg = unitConfig.getConfig(unit);
            slots = (npcCfg != null) ? npcCfg.npcSkillList : null;
        }
        int resolved = pickNormalAttackSkillId(slots, skillConfig);
        if (resolved > 0) {
            return resolved;
        }
        // 兜底：单位配置表尚未下发（离线/单测环境）时回退到历史常量，
        // 但仅当该技能确实存在于配置表时才采用 —— 生产配置表（268 条）里没有 1001，不会命中。
        return (skillConfig != null && skillConfig.getSkillConfig(NORMAL_ATTACK_SKILL_ID) != null)
                ? NORMAL_ATTACK_SKILL_ID
                : 0;
    }

    /**
     * 从单位配置表的技能槽里挑出普攻技能（对齐 C++：取 bIfNomalAttack 的那一条）。
     *
     * @param slots 单位配置表的技能槽（可为 null）
     * @return 普攻技能 ID；没有则返回 0
     */
    public static int pickNormalAttackSkillId(int[] slots, SkillConfigManager skillConfig) {
        if (slots == null || skillConfig == null) {
            return 0;
        }
        for (int skillId : slots) {
            if (skillId <= 0) {
                continue;
            }
            SkillConfig cfg = skillConfig.getSkillConfig(skillId);
            if (cfg != null && cfg.isNormalAttack()) {
                return skillId;
            }
        }
        return 0;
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
        int normalAttackSkillId = resolveNormalAttackSkillId(session, attacker);
        Skill effectiveNormalAttackSkill = normalAttackSkill != null
                ? normalAttackSkill
                : (effectiveSkillManager != null && normalAttackSkillId > 0
                        ? effectiveSkillManager.ensureSkill(normalAttackSkillId) : null);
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
                        effectiveNormalAttackSkill.getSkillId(),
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
        return !skillManager.hasOtherRunningSkill(normalAttackSkill.getSkillId());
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
