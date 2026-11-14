package com.gzc.just.play.last.war.sceneserver.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

import jakarta.annotation.PreDestroy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalActorRuntime;
import com.gzc.just.play.last.war.sceneserver.SceneNettyServer;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleRootComponent;
import com.gzc.just.play.last.war.sceneserver.battle.di.DaggerBattleRootComponent;
import com.gzc.just.play.last.war.sceneserver.battle.di.ProcessSingletonSeed;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleActorRuntime;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.global.SceneGlobalActorRuntime;

/**
 * 批次 8.2c-7 骨架对齐守卫：全局 actor 由图构造、图入口自管启停、业务对象显式接线，
 * 且 D7.3 判定 4 的「每场战斗一个 BattleActorRuntime」有意差异保持不变。
 *
 * <p>只做结构与反射断言，SHALL NOT 实例化 23 参的图入口；命令边界由
 * {@code SceneGlobalActorRuntimeTest} 与全量回归覆盖。
 */
@DisplayName("scene 骨架对齐：全局 actor 由图构造 / 图入口启停 / 每战斗 actor 不变")
class SceneProcessGraphAlignmentTest {

    @Test
    @DisplayName("全局 actor SHALL 不再由 Spring 扫描，且仍继承 common 基类、保持无 tick")
    void globalActorShallBeGraphOwnedAndKeepBaseClass() {
        assertNull(SceneGlobalActorRuntime.class.getAnnotation(Component.class),
            "SceneGlobalActorRuntime must not be a Spring bean after 8.2c-7");
        assertTrue(ProcessGlobalActorRuntime.class.isAssignableFrom(SceneGlobalActorRuntime.class));
        assertEquals(0L, new SceneGlobalActorRuntime().getTickIntervalMillis());
    }

    @Test
    @DisplayName("BattleRootComponent SHALL 提供 @Singleton 的全局 actor")
    void rootComponentShallProvideSingletonGlobalActor() {
        BattleRootComponent component = DaggerBattleRootComponent.builder()
            .singletonSeed(mock(ProcessSingletonSeed.class))
            .build();
        assertNotNull(component.globalActor());
        assertSame(component.globalActor(), component.globalActor());
    }

    @Test
    @DisplayName("SceneNettyServer SHALL NOT 再持有或启停全局 actor")
    void nettyServerShallNotOwnGlobalActorLifecycle() {
        assertThrows(NoSuchFieldException.class,
            () -> SceneNettyServer.class.getDeclaredField("globalActor"));
        assertThrows(NoSuchMethodException.class,
            () -> SceneNettyServer.class.getDeclaredMethod("startGlobalActor"));
        assertThrows(NoSuchMethodException.class,
            () -> SceneNettyServer.class.getDeclaredMethod("stopGlobalActor"));
    }

    @Test
    @DisplayName("EnhancedBattleSessionManager SHALL 以 setter 显式接线，SHALL NOT 靠 @Autowired 注入")
    void managerShallBeWiredBySetter() throws Exception {
        assertNotNull(EnhancedBattleSessionManager.class.getDeclaredMethod(
            "setGlobalActor", SceneGlobalActorRuntime.class));
        Field field = EnhancedBattleSessionManager.class.getDeclaredField("globalActor");
        assertNull(field.getAnnotation(Autowired.class),
            "globalActor must be wired by ProcessGraphEntry, not Spring");
    }

    @Test
    @DisplayName("图入口 SHALL 不构造注入全局 actor，SHALL 自管 @PreDestroy 停止")
    void graphEntryShallNotConstructorInjectGlobalActor() throws Exception {
        for (Constructor<?> ctor : ProcessGraphEntry.class.getDeclaredConstructors()) {
            for (Class<?> parameter : ctor.getParameterTypes()) {
                assertFalse(parameter == SceneGlobalActorRuntime.class,
                    "ProcessGraphEntry must not receive global actor via constructor");
            }
        }
        Field field = ProcessGraphEntry.class.getDeclaredField("globalActor");
        assertFalse(Modifier.isFinal(field.getModifiers()),
            "globalActor must be assigned from the graph in @PostConstruct");
        Method shutdown = ProcessGraphEntry.class.getDeclaredMethod("shutdownGraph");
        assertNotNull(shutdown.getAnnotation(PreDestroy.class));
    }

    @Test
    @DisplayName("D7.3 判定 4：每战斗 50ms tick 与 100ms 心跳 SHALL 保持不变")
    void perBattleActorShallRemainUnchanged() throws Exception {
        Field tick = BattleActorRuntime.class.getDeclaredField("TICK_INTERVAL_MS");
        Field heartbeat = BattleActorRuntime.class.getDeclaredField("HEARTBEAT_INTERVAL_MS");
        tick.setAccessible(true);
        heartbeat.setAccessible(true);
        assertEquals(50L, tick.getLong(null));
        assertEquals(100L, heartbeat.getLong(null));
    }
}
