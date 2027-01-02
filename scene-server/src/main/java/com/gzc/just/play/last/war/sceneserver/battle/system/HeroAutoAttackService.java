package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.ai.HeroAiState;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.process.HeroSkillChaseService;
import com.gzc.just.play.last.war.sceneserver.process.UnitSkillManagerAccess;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;

/**
 * Hero 自动普攻执行器公共逻辑。
 * <p>
 * 在 Java 侧以 battle tick 方式承接 C++ `AskStartAutoAttack + AttackHeartBeat` 的最小闭环：
 * - `Pursue`：超距时以 500ms 节流刷新追击目标点；
 * - `UseSkill`：进入普攻距离后停移，并在普攻技能可起手时交给 `UnitSkillManagerAccess.startCastSkill(...)`。
 */
@BattleScope
public class HeroAutoAttackService implements InBattleService, HeroAutoAttackAccess {

    /** 阵营关系判定服务，由编译期图注入。 */
    private final CampRelationService campRelationService;

    /** 单位运行态查询窄接口，由编译期图注入。 */
    private final GameUnitQueryAccess gameUnitQueryAccess;

    /** 本场技能追击判定服务，由编译期图注入。 */
    private final HeroAiStateService heroAiStateService;

    private final HeroSkillChaseService heroSkillChaseService;

    /** 本场单位查询服务，由编译期图注入。 */
    private final GameUnitQueryService gameUnitQueryService;

    @Inject
    public HeroAutoAttackService(HeroSkillChaseService heroSkillChaseService,
        GameUnitQueryService gameUnitQueryService,
        HeroAiStateService heroAiStateService, GameUnitQueryAccess gameUnitQueryAccess,
            CampRelationService campRelationService) {
        this.campRelationService = campRelationService;
        this.gameUnitQueryAccess = gameUnitQueryAccess;
        this.heroSkillChaseService = heroSkillChaseService;
        this.gameUnitQueryService = gameUnitQueryService;
        this.heroAiStateService = heroAiStateService;
    }

                /**
     * 兜底普攻技能 ID。
     *
     * <p>注意：C++ 配置表（SkillCfg_manager.xml，共 268 条技能）里并不存在 1001 这条配置，
     * 真实普攻技能是按单位配置表解析出来的（见 {@link #resolveNormalAttackSkillId}）。
     * 该常量仅为兼容既有 robot-AI 判定链路保留，战斗主链路不得再直接使用。
     */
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
    public int resolveNormalAttackSkillId(BattleConfigLookup config, GameUnit unit) {
        if (config == null || unit == null) {
            return 0;
        }
        UnitConfigManager unitConfig = config.getUnitConfig();
        SkillConfigManager skillConfig = config.getSkillConfig();
        if (unitConfig == null || skillConfig == null) {
            return 0;
        }

        int[] slots = null;
        if (unit instanceof Hero hero) {
            slots = unitConfig.getHeroSkillList(hero.getHeroTypeId());
        } else if (unit instanceof NPC) {
            // NPC 走 UnitConfigManager.getConfig(unit)（对齐 C++ CSSNPC::LoadNPCCfg -> aun32SkillList）
            UnitConfig npcCfg = unitConfig.getConfig(unit);
            slots = (npcCfg != null) ? npcCfg.npcSkillList : null;
        }
        int resolved = pickNormalAttackSkillId(slots, skillConfig);
        if (resolved > 0) {
            return resolved;
        }
        // 兜底：单位配置表尚未下发（离线/单测环境）时回退到历史常量，
        // 但仅当该技能确实存在于配置表时才采用 —— 生产配置表（268 条）里没有 1001，不会命中。
        return (skillConfig != null && skillConfig.getSkillConfig(BattleSystemConsts.NORMAL_ATTACK_SKILL_ID) != null)
            ? BattleSystemConsts.NORMAL_ATTACK_SKILL_ID
            : 0;
    }

    /**
     * 从单位配置表的技能槽里挑出普攻技能（对齐 C++：取 bIfNomalAttack 的那一条）。
     *
     * @param slots 单位配置表的技能槽（可为 null）
     * @return 普攻技能 ID；没有则返回 0
     */
    public int pickNormalAttackSkillId(int[] slots, SkillConfigManager skillConfig) {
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

    public void processAutoAttack(BattleUnitLookup unitLookup, BattleConfigLookup config,
        GameUnit attacker,
        UnitSkillManagerAccess skillManager,
        Skill normalAttackSkill,
        long nowMillis) {
        if (unitLookup == null || attacker == null) {
            return;
        }

        // 自动普攻运行态已随英雄 AI 组件存储，直接读单位，不再经 battle 级索引反查
        HeroAiState heroAi = heroAiOf(attacker);
        if (heroAi == null || !heroAi.isAutoAttacking()) {
            return;
        }

        UnitSkillManagerAccess effectiveSkillManager =
            skillManager != null ? skillManager : unitLookup.getSkillManager(attacker.getObjectId());
        int normalAttackSkillId = resolveNormalAttackSkillId(config, attacker);
        Skill effectiveNormalAttackSkill = normalAttackSkill != null
            ? normalAttackSkill
            : (effectiveSkillManager != null && normalAttackSkillId > 0
                ? effectiveSkillManager.ensureSkill(normalAttackSkillId)
                : null);
        if (effectiveSkillManager == null || effectiveNormalAttackSkill == null
            || !isAutoAttackAllowed(attacker, effectiveSkillManager, effectiveNormalAttackSkill)) {
            clearAutoAttack(attacker);
            return;
        }

        GameUnit target = resolveCurrentTarget(unitLookup, attacker, heroAi, nowMillis);
        if (target == null) {
            clearAutoAttack(attacker);
            return;
        }

        if (heroSkillChaseService.canStartSkillNow(effectiveNormalAttackSkill, attacker, target)) {
            heroAiStateService.enterUseSkill(heroAi);
            if (gameUnitQueryAccess.isMoving(attacker)) {
                gameUnitQueryService.getMovementAccess(attacker).stopMove(attacker, false);
            }
            if (!effectiveNormalAttackSkill.isRunning()
                && effectiveNormalAttackSkill.canCast(nowMillis, attacker.getCurrentMana())) {
                effectiveSkillManager.startCastSkill(
                    effectiveNormalAttackSkill.getSkillId(),
                    target,
                    (float) target.getPosX(),
                    (float) target.getPosY(),
                    (float) target.getPosZ(),
                    nowMillis);
            }
            return;
        }

        heroAiStateService.enterPursue(heroAi, target.getPosX(), target.getPosZ());
        if (shouldRefreshPursueMove(attacker, heroAi, target, nowMillis)) {
            gameUnitQueryService.getMovementAccess(attacker).moveToPosition(attacker, target.getPosX(),
                target.getPosZ(),
                gameUnitQueryAccess.getSpeed(attacker));
            heroAiStateService.markAutoAttackMoveIssued(heroAi, target.getPosX(), target.getPosZ(), nowMillis);
        }
    }

    private boolean isAutoAttackAllowed(GameUnit attacker,
        UnitSkillManagerAccess skillManager,
        Skill normalAttackSkill) {
        if (attacker == null || skillManager == null || normalAttackSkill == null || attacker.isDead()) {
            return false;
        }
        if (gameUnitQueryAccess.isUnderControl(attacker) || attacker.isStunned() || attacker.isRooted()) {
            return false;
        }
        if (attacker.isBlinded() || attacker.isDisarmed()) {
            return false;
        }
        // 对齐 C++ CSSAI_Hero::AskStartAutoAttack（SSAI_Hero.cpp:135-176）：只有同名技能正在运行才拒绝。
        // 旧实现用 hasOtherRunningSkill（有别的技术在跑就拒）方向相反，会让英雄放了任意技能后永久打不出普攻。
        return !skillManager.hasSameRunningSkill(normalAttackSkill.getSkillId());
    }

    private GameUnit resolveCurrentTarget(BattleUnitLookup lookup,
        GameUnit attacker,
        HeroAiState heroAi,
        long nowMillis) {
        if (lookup == null || attacker == null || heroAi == null) {
            return null;
        }

        long lockedTargetObjGuid = attacker.getLockedTargetObjGuid();
        long desiredTargetObjGuid = heroAi.getAutoAttackTargetObjGuid();
        if (lockedTargetObjGuid > 0L) {
            desiredTargetObjGuid = lockedTargetObjGuid;
        }

        if (desiredTargetObjGuid <= 0L) {
            return null;
        }

        GameUnit target = lookup.getUnit(desiredTargetObjGuid);
        if (target == null || target.isDead() || target.isReliving()
            || !campRelationService.isEnemy(attacker.getCamp(), target.getCamp())) {
            return null;
        }

        if (desiredTargetObjGuid != heroAi.getAutoAttackTargetObjGuid()) {
            heroAiStateService.retargetAutoAttack(heroAi, desiredTargetObjGuid, nowMillis);
        }
        return target;
    }

    private boolean shouldRefreshPursueMove(GameUnit attacker,
        HeroAiState heroAi,
        GameUnit target,
        long nowMillis) {
        if (attacker == null || heroAi == null || target == null) {
            return false;
        }
        if (!gameUnitQueryAccess.isMoving(attacker)) {
            return true;
        }
        if (nowMillis - heroAi.getAutoAttackMoveIssueMillis() <= BattleSystemConsts.AUTO_ATTACK_MOVE_REFRESH_MS) {
            return false;
        }
        return Double.compare(target.getPosX(), heroAi.getAutoAttackTargetX()) != 0
            || Double.compare(target.getPosZ(), heroAi.getAutoAttackTargetZ()) != 0;
    }

    /**
     * 返回单位的英雄 AI 组件（对齐 C++ {@code CSSAI_Hero}）。
     *
     * @param unit 战斗单位
     * @return 英雄 AI 组件；单位不是英雄时返回 null
     */
    private HeroAiState heroAiOf(GameUnit unit) {
        return unit instanceof Hero hero ? hero.getHeroAi() : null;
    }

    private void clearAutoAttack(GameUnit attacker) {
        HeroAiState heroAi = heroAiOf(attacker);
        if (heroAi != null) {
            heroAiStateService.stopAutoAttack(heroAi);
        }
        if (attacker != null && gameUnitQueryAccess.isMoving(attacker)) {
            gameUnitQueryService.getMovementAccess(attacker).stopMove(attacker, false);
        }
    }
}
