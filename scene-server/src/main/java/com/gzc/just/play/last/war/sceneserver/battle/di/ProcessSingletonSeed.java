package com.gzc.just.play.last.war.sceneserver.battle.di;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleCombatAppService;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleEntryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.phase.BattlePhaseAppService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleRecoveryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSpecialActionAppService;
import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.BattleFinishProtectConfig;
import com.gzc.just.play.last.war.sceneserver.config.CommonWildMonsterConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideHurtBuildConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapBaseConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapObjConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.SceneFunctionSwitchManager;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;

/**
 * 进程级单例的显式集合：由启动壳在构造期一次性打包，经 {@code @BindsInstance} 进入编译期 DI 图。
 *
 * <p>SHALL NOT 依赖 Spring 容器反查，SHALL NOT 提供按类型查询的全局入口；
 * 每个进程级单例是一个具名字段，编译期即可核对完整性。
 * 与旧桥接模块的区别：不含任何 Spring 类型、无 setter 绕行、无运行时装配期回填。
 */
@Getter
@RequiredArgsConstructor
public class ProcessSingletonSeed {

    private final NavMapManager navMapManager;

    private final GuideHurtBuildConfigManager guideHurtBuildConfig;

    private final MapObjConfigManager mapObjConfig;

    private final AltarBornNpcConfigManager altarBornNpcConfig;

    private final CommonWildMonsterConfigManager commonWildMonsterConfig;

    private final GuideBornNpcConfigManager guideBornNpcConfig;

    private final RobotAiConfigManager robotAiConfig;

    private final PassiveSkillConfigManager passiveSkillConfig;

    private final SkillConfigManager skillConfig;

    private final UnitConfigManager unitConfig;

    private final EnhancedBattleSessionManager enhancedBattleSessionManager;

    private final BattleFinishProtectConfig protectConfig;

    private final MapBaseConfigManager mapBaseConfig;

    private final BattleService battleService;

    private final BattleGoodsService battleGoodsService;

    private final BattleRecoveryAppService battleRecoveryAppService;

    private final BattleSpecialActionAppService battleSpecialActionAppService;

    private final BattleCombatAppService battleCombatAppService;

    private final BattleEntryAppService battleEntryAppService;

    private final BattlePhaseAppService battlePhaseAppService;

    private final GateServerManager gateServerManager;

    private final SceneFunctionSwitchManager functionSwitch;
}
