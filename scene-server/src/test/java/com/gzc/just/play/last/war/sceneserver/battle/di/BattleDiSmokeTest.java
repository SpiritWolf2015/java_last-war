package com.gzc.just.play.last.war.sceneserver.battle.di;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;

import javax.inject.Singleton;

import dagger.BindsInstance;
import dagger.Component;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.GuideBattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveSkillTriggerTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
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
import com.gzc.just.play.last.war.sceneserver.passive.PassiveConfigServices;
import com.gzc.just.play.last.war.sceneserver.process.BattleEntryAppService;
import com.gzc.just.play.last.war.sceneserver.process.BattleService;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.process.PassiveSkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.PassiveSkillConfigStoreImpl;
import com.gzc.just.play.last.war.sceneserver.process.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPassiveEffectConfigQueryDao;

/**
 * 战斗对象图骨架的编译期装配守卫。
 *
 * <p>验证根组件能构建、进程级单例显式集合确实进了图、每场子组件彼此独立、
 * 战斗根对象是子组件唯一出口。战斗级 service 逐个迁入图后，这些断言仍需成立。
 */
@DisplayName("战斗对象图骨架：根组件 / 显式集合 / 每场子组件")
class BattleDiSmokeTest {

    /** 探测组件：单独暴露进程级单例，避免给生产根组件增加额外出口。 */
    @Singleton
    @Component(modules = ProcessSingletonModule.class)
    interface SingletonProbeComponent {

        NavMapManager navMapManager();

        UnitConfigManager unitConfig();

        /** 构建器：进程级单例集合由测试显式传入。 */
        @Component.Builder
        interface Builder {

            @BindsInstance
            Builder singletonSeed(ProcessSingletonSeed seed);

            SingletonProbeComponent build();
        }
    }

    private static ProcessSingletonSeed newSingletons(NavMapManager navMapManager) {
        return new ProcessSingletonSeed(navMapManager, new GuideHurtBuildConfigManager(),
            new MapObjConfigManager(), new AltarBornNpcConfigManager(),
            new CommonWildMonsterConfigManager(), new GuideBornNpcConfigManager(),
            new RobotAiConfigManager(),
            new PassiveSkillConfigManager(new ProcessPassiveEffectConfigQueryDao(),
                new PassiveSkillTriggerTypeService(), PassiveConfigServices.EFFECT, PassiveConfigServices.SKILL,
                    BattleValueFactoryServices.DAO, new PassiveSkillConfigStoreImpl()),
            new SkillConfigManager(new CampRelationService(new ProcessGameObjectCampQueryDao()),
                new BattleUnitImpactService(), new SkillTypeService()),
                new UnitConfigManager(),
            mock(EnhancedBattleSessionManager.class), mock(BattleFinishProtectConfig.class),
            new MapBaseConfigManager(), mock(BattleService.class), mock(BattleEntryAppService.class),
            mock(GateServerManager.class), new SceneFunctionSwitchManager());
    }

    private static BattleRootComponent newRoot() {
        return DaggerBattleRootComponent.builder()
            .singletonSeed(newSingletons(mock(NavMapManager.class)))
            .build();
    }

    private static BattleSeed newSeed(long battleId, SceneBattleType battleType) {
        return new BattleSeed(battleId, "Battle-" + battleId, 112L, battleType, null, null);
    }

    @Test
    @DisplayName("进程级单例显式集合应进入根组件")
    void singletonsShouldBeProvidedIntoRootComponent() {
        NavMapManager navMapManager = mock(NavMapManager.class);
        SingletonProbeComponent probe = DaggerBattleDiSmokeTest_SingletonProbeComponent.builder()
            .singletonSeed(newSingletons(navMapManager))
            .build();

        assertSame(navMapManager, probe.navMapManager(), "显式集合应提供同一实例");
        assertNotNull(probe.unitConfig(), "配置管理器应可从图中取得");
    }

    @Test
    @DisplayName("每场战斗派生独立组件与独立战斗根对象")
    void eachBattleShouldGetIndependentComponentAndSession() {
        BattleComponent.Factory factory = newRoot().battleComponentFactory();

        BattleSession first = factory.create(newSeed(1001L, SceneBattleType.MATCH)).battleSession();
        BattleSession second = factory.create(newSeed(1002L, SceneBattleType.MATCH)).battleSession();

        assertNotSame(first, second, "跨战斗 SHALL NOT 共享战斗根对象");
        assertEquals(1001L, first.getCapabilityBundle().getBattleId());
        assertEquals(1002L, second.getCapabilityBundle().getBattleId());
    }

    @Test
    @DisplayName("BattleScope 保证同一组件内战斗根对象只创建一次")
    void battleScopeShouldKeepSingleSessionPerComponent() {
        BattleComponent component = newRoot().battleComponentFactory()
            .create(newSeed(2001L, SceneBattleType.MATCH));

        assertSame(component.battleSession(), component.battleSession(), "同一组件内应复用同一实例");
    }

    @Test
    @DisplayName("GUIDE1 入参应创建 GuideBattleSession")
    void guide1SeedShouldCreateGuideBattleSession() {
        BattleSession session = newRoot().battleComponentFactory()
            .create(newSeed(3001L, SceneBattleType.GUIDE1)).battleSession();

        assertInstanceOf(GuideBattleSession.class, session);
    }
}
