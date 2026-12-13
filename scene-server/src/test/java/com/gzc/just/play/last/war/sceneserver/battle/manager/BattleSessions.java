package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.mockito.Mockito.mock;

import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleCombatAppService;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleComponent;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleSeed;
import com.gzc.just.play.last.war.sceneserver.battle.di.DaggerBattleRootComponent;
import com.gzc.just.play.last.war.sceneserver.battle.di.ProcessSingletonSeed;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleEntryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsService;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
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
 * 测试侧统一入口：收口各测试文件里对战斗根对象的直接构造，
 * 改由 {@link BattleComponent} 装配，保证测试与生产走同一条对象图路径。
 *
 * <p>进程级单例显式集合由测试构造（配置类用默认实例、服务类用 mock），
 * 与生产一样经 {@link ProcessSingletonSeed} 进入编译期图，跨用例互不影响。
 */
public final class BattleSessions {

    private static final BattleComponent.Factory COMPONENT_FACTORY = DaggerBattleRootComponent.builder()
        .singletonSeed(new ProcessSingletonSeed(new NavMapManager(), new GuideHurtBuildConfigManager(),
            new MapObjConfigManager(), new AltarBornNpcConfigManager(), new CommonWildMonsterConfigManager(),
            new GuideBornNpcConfigManager(), new RobotAiConfigManager(), new PassiveSkillConfigManager(),
            new SkillConfigManager(), new UnitConfigManager(),
            mock(EnhancedBattleSessionManager.class), mock(BattleFinishProtectConfig.class),
            new MapBaseConfigManager(), mock(BattleService.class), mock(BattleGoodsService.class),
            mock(BattleRecoveryAppService.class), mock(BattleSpecialActionAppService.class),
            mock(BattleCombatAppService.class), mock(BattleEntryAppService.class),
            mock(BattlePhaseAppService.class), mock(GateServerManager.class), new SceneFunctionSwitchManager()))
        .build()
        .battleComponentFactory();

    private BattleSessions() {
    }

    /**
     * 创建普通战斗 session。
     *
     * @param battleId 战斗 ID
     * @param battleName 战斗名称
     * @return 由组件装配的 session
     */
    public static BattleSession create(long battleId, String battleName) {
        return create(battleId, battleName, SceneBattleType.MATCH);
    }

    /**
     * 创建引导战 session。
     *
     * @param battleId 战斗 ID
     * @param battleName 战斗名称
     * @return 由组件装配的 GuideBattleSession
     */
    public static GuideBattleSession createGuide(long battleId, String battleName) {
        return (GuideBattleSession) create(battleId, battleName, SceneBattleType.GUIDE1);
    }

    private static BattleSession create(long battleId, String battleName, SceneBattleType battleType) {
        return createComponent(battleId, battleName, battleType).battleSession();
    }

    /**
     * 创建独立的战斗组件，供需要同时取根对象与 L0 出口的测试使用。
     *
     * @param battleId 战斗 ID
     * @param battleName 战斗名称
     * @param battleType 战斗类型
     * @return 独立的战斗组件
     */
    public static BattleComponent createComponent(long battleId, String battleName,
        SceneBattleType battleType) {
        BattleSeed seed = new BattleSeed(battleId, battleName, BattleSession.DEFAULT_MINI_BATTLE_OBJ_NUM,
            battleType, null, null);
        return COMPONENT_FACTORY.create(seed);
    }
}
