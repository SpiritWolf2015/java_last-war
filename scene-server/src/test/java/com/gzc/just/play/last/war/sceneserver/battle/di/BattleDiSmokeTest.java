package com.gzc.just.play.last.war.sceneserver.battle.di;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;

import javax.inject.Singleton;

import dagger.Component;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.GuideBattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.config.AltarBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.CommonWildMonsterConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideBornNpcConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.GuideHurtBuildConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.MapObjConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;

/**
 * 战斗对象图骨架的编译期装配守卫。
 *
 * <p>与 {@code AnnotationProcessorOrderTest} 同类，验证的是 Dagger 组件定义本身：
 * 根组件能构建、Spring 单例确实进了图、每场子组件彼此独立、战斗根对象是子组件唯一出口。
 * 战斗级 service 逐个迁入图后，这些断言仍需成立。
 */
@DisplayName("战斗对象图骨架：根组件 / 桥接 / 每场子组件")
class BattleDiSmokeTest {

    /** 探测组件：单独暴露桥接单例，避免给生产根组件增加额外出口。 */
    @Singleton
    @Component(modules = SpringBridgeModule.class)
    interface BridgeProbeComponent {

        NavMapManager navMapManager();

        UnitConfigManager unitConfig();

        /** 构建器：桥接模块由测试显式传入。 */
        @Component.Builder
        interface Builder {

            Builder springBridgeModule(SpringBridgeModule module);

            BridgeProbeComponent build();
        }
    }

    private static SpringBridgeModule newBridge(NavMapManager navMapManager) {
        return new SpringBridgeModule(navMapManager, new GuideHurtBuildConfigManager(),
            new MapObjConfigManager(), new AltarBornNpcConfigManager(),
            new CommonWildMonsterConfigManager(), new GuideBornNpcConfigManager(),
            new RobotAiConfigManager(), new PassiveSkillConfigManager(),
            new SkillConfigManager(), new UnitConfigManager());
    }

    private static BattleRootComponent newRoot() {
        return DaggerBattleRootComponent.builder()
            .springBridgeModule(newBridge(mock(NavMapManager.class)))
            .build();
    }

    private static BattleSeed newSeed(long battleId, BattleInfo.BattleType battleType) {
        return new BattleSeed(battleId, "Battle-" + battleId, 112L, battleType, null, null, null);
    }

    @Test
    @DisplayName("进程级单例经 SpringBridgeModule 进入根组件")
    void springSingletonsShouldBeBridgedIntoRootComponent() {
        NavMapManager navMapManager = mock(NavMapManager.class);
        BridgeProbeComponent probe = DaggerBattleDiSmokeTest_BridgeProbeComponent.builder()
            .springBridgeModule(newBridge(navMapManager))
            .build();

        assertSame(navMapManager, probe.navMapManager(), "桥接后应是 Spring 持有的同一实例");
        assertNotNull(probe.unitConfig(), "10 个配置管理器应可从图中取得");
    }

    @Test
    @DisplayName("每场战斗派生独立组件与独立战斗根对象")
    void eachBattleShouldGetIndependentComponentAndSession() {
        BattleComponent.Factory factory = newRoot().battleComponentFactory();

        BattleSession first = factory.create(newSeed(1001L, BattleInfo.BattleType.MATCH)).battleSession();
        BattleSession second = factory.create(newSeed(1002L, BattleInfo.BattleType.MATCH)).battleSession();

        assertNotSame(first, second, "跨战斗 SHALL NOT 共享战斗根对象");
        assertEquals(1001L, first.getBattleId());
        assertEquals(1002L, second.getBattleId());
    }

    @Test
    @DisplayName("BattleScope 保证同一组件内战斗根对象只创建一次")
    void battleScopeShouldKeepSingleSessionPerComponent() {
        BattleComponent component = newRoot().battleComponentFactory()
            .create(newSeed(2001L, BattleInfo.BattleType.MATCH));

        assertSame(component.battleSession(), component.battleSession(), "同一组件内应复用同一实例");
    }

    @Test
    @DisplayName("GUIDE1 入参应创建 GuideBattleSession")
    void guide1SeedShouldCreateGuideBattleSession() {
        BattleSession session = newRoot().battleComponentFactory()
            .create(newSeed(3001L, BattleInfo.BattleType.GUIDE1)).battleSession();

        assertInstanceOf(GuideBattleSession.class, session);
    }
}
