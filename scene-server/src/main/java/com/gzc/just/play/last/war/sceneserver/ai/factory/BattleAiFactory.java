package com.gzc.just.play.last.war.sceneserver.ai.factory;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.ai.robot.BattleAiNodeDeps;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.AIConfig;
import com.gzc.just.play.last.war.sceneserver.battle.system.AiConfigFactory;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteAccess;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfig;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NpcAiKind;
import com.gzc.just.play.last.war.sceneserver.process.AiBehaviorService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryAccess;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;

/**
 * AI 运行时工厂：承接 {@link AiBehaviorService} 的创建。
 *
 * <p>对齐 design D4：AiBehaviorService 带运行时参数（owner）创建，构造器注入不适用；
 * 由本工厂按 owner 的 NPC 类型装配对应的 {@link AIConfig}，对外暴露带运行时参数的创建方法。
 * 调用方 SHALL NOT 再直接 new AiBehaviorService 或经静态入口创建。
 *
 * <p>per-battle 实例：每场战斗一份，由 BattleSession 持有，后续阶段迁入 BattleComponent 图。
 */
@BattleScope
public class BattleAiFactory implements InBattleService {

    /** 纯函数服务 / dao，由编译期图注入。 */
    private final ProcessPositionQueryDao processPositionQueryDao;

    /** 单位运行态具名写入窄接口，由编译期图注入。 */
    private final GameUnitWriteAccess gameUnitWriteAccess;

    /** GameUnit 运行态查询窄接口，由编译期图注入。 */
    private final ProcessGameUnitQueryAccess processGameUnitQueryAccess;
    @Inject
    public BattleAiFactory(BattleAiNodeDeps deps, ProcessGameUnitQueryAccess processGameUnitQueryAccess,
        GameUnitWriteAccess gameUnitWriteAccess, ProcessPositionQueryDao processPositionQueryDao) {
        this.processPositionQueryDao = processPositionQueryDao;
        this.gameUnitWriteAccess = gameUnitWriteAccess;
        this.processGameUnitQueryAccess = processGameUnitQueryAccess;
        this.gameUnitQueryService = deps.getGameUnitQueryService();
        this.aiConfigFactory = deps.getAiConfigFactory();
        this.nodeDeps = deps;
    }
    private final GameUnitQueryService gameUnitQueryService;

    private final AiConfigFactory aiConfigFactory;

    private final BattleAiNodeDeps nodeDeps;

    /**
     * 按单位类型创建 NPC AI 控制器。
     *
     * @param owner AI 所属单位
     * @return 已装配对应 AI 配置的控制器
     */
    public AiBehaviorService createForUnit(GameUnit owner) {
        if (owner instanceof NPC npc) {
            return new AiBehaviorService(owner, buildNpcConfig(npc), nodeDeps, processGameUnitQueryAccess,
                gameUnitWriteAccess, processPositionQueryDao);
        }
        return new AiBehaviorService(owner, aiConfigFactory.createDefault(), nodeDeps, processGameUnitQueryAccess,
            gameUnitWriteAccess, processPositionQueryDao);
    }

    private AIConfig buildNpcConfig(NPC npc) {
        if (npc == null) {
            return aiConfigFactory.createDefault();
        }
        NpcAiKind kind = gameUnitQueryService.getBehaviorAccess(npc).resolveAiKind(npc);
        if (kind == NpcAiKind.SOLDIER) {
            return aiConfigFactory.createSoldierDefault();
        }
        if (kind == NpcAiKind.WILD) {
            return aiConfigFactory.createWildDefault();
        }
        if (kind == NpcAiKind.BUILDING) {
            AIConfig config = aiConfigFactory.createBuildingDefault();
            applyBuildingRanges(config, npc);
            return config;
        }
        return aiConfigFactory.createDefault();
    }

    /**
     * 对齐 C++ CSSNPC::GetSight 与 CSSAI_Building：建筑索敌/开火距离来自 NPCCfg，
     * 不用 AIConfig 默认的 300/150（箭塔 n32GuardDist=n32AttackDist=1450）。
     */
    private void applyBuildingRanges(AIConfig config, NPC npc) {
        BattleConfigLookup lookup = npc.getBattleSession();
        if (lookup == null || lookup.getUnitConfig() == null) {
            return;
        }

        UnitConfig unitCfg = lookup.getUnitConfig().getConfig(npc);
        if (unitCfg == null) {
            return;
        }

        if (unitCfg.guardDist > 0) {
            config.setDetectionRange(unitCfg.guardDist);
        }
        if (unitCfg.getBaseAttackDist() > 0) {
            config.setAttackRange(unitCfg.getBaseAttackDist());
        }
        applyAttackIntervalFromSkill(config, lookup, unitCfg);
    }

    /**
     * 对齐 C++ CSSSkill::IfSkillUsable 的技能冷却：AI 层节流值与普攻技能 CD 同源，
     * 不再用 AIConfig 默认的 1000ms（箭塔 1150501/1150601 的 n32CoolDown=1300）。
     */
    private void applyAttackIntervalFromSkill(AIConfig config, BattleConfigLookup lookup,
        UnitConfig unitCfg) {
        if (lookup.getSkillConfig() == null || unitCfg.npcSkillList == null) {
            return;
        }
        for (int skillId : unitCfg.npcSkillList) {
            SkillConfig skillCfg = lookup.getSkillConfig().getSkillConfig(skillId);
            if (skillCfg != null && skillCfg.isNormalAttack() && skillCfg.getCooldownTime() > 0) {
                config.setAttackInterval(skillCfg.getCooldownTime());
                return;
            }
        }
    }
}
