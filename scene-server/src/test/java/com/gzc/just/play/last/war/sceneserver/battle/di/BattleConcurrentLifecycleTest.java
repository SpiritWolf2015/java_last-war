package com.gzc.just.play.last.war.sceneserver.battle.di;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.function.Function;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.thread.VirtualExecutors;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoServices;
import com.gzc.just.play.last.war.sceneserver.process.BattleSessionRegistry;

/**
 * 多场战斗并发创建与结束后回收的回归守卫。
 *
 * <p>验证 Dagger 每场子组件在并发下彼此隔离：战斗根对象与其内部战斗级对象均不跨战斗共享，
 * 进程级配置仍按桥接语义共享；战斗结束后经注册表解绑，索引不再残留引用。
 */
@DisplayName("多场战斗并发与结束后回收：每场对象图隔离")
class BattleConcurrentLifecycleTest {

    /** 并发创建的战斗场数。 */
    private static final int BATTLE_COUNT = 8;

    /** 并发创建使用的固定并发度。 */
    private static final int PARALLELISM = 4;

    /** 测试用战斗 ID 起始值，避免与既有测试的战斗 ID 冲突。 */
    private static final long BASE_BATTLE_ID = 9000L;

    @Test
    @DisplayName("并发创建多场战斗时，每场战斗根对象与战斗级对象均彼此隔离")
    void concurrentBattlesShouldHaveIsolatedObjectGraphs() throws Exception {
        ExecutorService executor =
            VirtualExecutors.newVirtualFixedExecutor(PARALLELISM, "battle-concurrent-test");
        List<BattleSession> sessions = new ArrayList<>();
        try {
            List<Callable<BattleSession>> tasks = new ArrayList<>();
            for (int i = 0; i < BATTLE_COUNT; i++) {
                long battleId = BASE_BATTLE_ID + i;
                tasks.add(() -> BattleSessions.create(battleId, "Battle-" + battleId));
            }
            for (Future<BattleSession> future : executor.invokeAll(tasks)) {
                sessions.add(future.get());
            }
        } finally {
            executor.shutdownNow();
        }

        assertEquals(BATTLE_COUNT, sessions.size());
        Set<BattleSession> distinct = Collections.newSetFromMap(new IdentityHashMap<>());
        distinct.addAll(sessions);
        assertEquals(BATTLE_COUNT, distinct.size(), "跨战斗 SHALL NOT 共享战斗根对象");
        for (int i = 0; i < BATTLE_COUNT; i++) {
            assertEquals(BASE_BATTLE_ID + i, sessions.get(i).getCapabilityBundle().getBattleId());
        }

        assertPerBattleObjectsIsolated(sessions, "UnitRegistry", s -> s.getUnitRegistry());
        assertPerBattleObjectsIsolated(sessions, "PlayerRuntimeService",
            s -> s.getPlayerRuntimeService());
        assertPerBattleObjectsIsolated(sessions, "SightSystem", s -> s.getCapabilityBundle().getSightSystem());
        assertPerBattleObjectsIsolated(sessions, "EffectFactory", s -> s.getCapabilityBundle().getEffectFactory());
        assertPerBattleObjectsIsolated(sessions, "AiFactory", s -> s.getCapabilityBundle().getAiFactory());
        assertPerBattleObjectsIsolated(sessions, "UnitFactory", s -> s.getCapabilityBundle().getUnitFactory());

        Object bridgedSkillConfig = sessions.get(0).getCapabilityBundle().getSkillConfig();
        for (BattleSession session : sessions) {
            assertSame(bridgedSkillConfig, session.getCapabilityBundle().getSkillConfig(),
                "进程级配置 SHALL 经 ProcessSingletonSeed 显式集合共享");
        }
    }

    @Test
    @DisplayName("同一场战斗内重复取战斗级对象 SHALL 复用同一实例")
    void battleScopeShouldReuseInstancesWithinOneBattle() {
        BattleSession session = BattleSessions.create(9100L, "Battle-9100");
        assertSame(session.getUnitRegistry(), session.getUnitRegistry());
        assertSame(session.getCapabilityBundle().getEffectFactory(), session.getCapabilityBundle().getEffectFactory());
        assertSame(session.getCapabilityBundle().getSightSystem(), session.getCapabilityBundle().getSightSystem());
    }

    @Test
    @DisplayName("战斗结束后经注册表解绑，索引不再残留引用且对象图本身保持完整")
    void finishedBattlesShouldBeReleasedFromRegistry() {
        BattleSessionRegistry registry = new BattleSessionRegistry(BattleInfoServices.SERVICE);
        List<BattleSession> sessions = new ArrayList<>();
        for (int i = 0; i < BATTLE_COUNT; i++) {
            long battleId = BASE_BATTLE_ID + i;
            BattleSession session = BattleSessions.create(battleId, "Battle-" + battleId);
            sessions.add(session);
            registry.registerBattle(battleId, new BattleInfo(), session);
        }
        assertEquals(BATTLE_COUNT, registry.getTotalBattleCount());
        for (int i = 0; i < BATTLE_COUNT; i++) {
            assertSame(sessions.get(i), registry.getBattleSession(BASE_BATTLE_ID + i));
        }

        for (int i = 0; i < BATTLE_COUNT; i++) {
            registry.unregisterBattle(BASE_BATTLE_ID + i);
        }

        assertEquals(0, registry.getTotalBattleCount());
        assertTrue(registry.getBattleSessions().isEmpty());
        for (int i = 0; i < BATTLE_COUNT; i++) {
            long battleId = BASE_BATTLE_ID + i;
            assertNull(registry.getBattleSession(battleId), "解绑后 SHALL NOT 残留战斗根对象引用");
            assertNull(registry.getBattleInfo(battleId), "解绑后 SHALL NOT 残留战斗元数据引用");
        }
        for (BattleSession session : sessions) {
            assertNotNull(session.getUnitRegistry(), "解绑只移除索引，对象图本身 SHALL 保持完整");
        }
    }

    /** 按引用（IdentityHashMap）确认同一类战斗级对象在每场都是不同实例。 */
    private static void assertPerBattleObjectsIsolated(List<BattleSession> sessions,
        String label, Function<BattleSession, Object> getter) {
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (BattleSession session : sessions) {
            Object instance = getter.apply(session);
            assertNotNull(instance, label + " 不应为 null");
            assertTrue(seen.add(instance), label + " 跨战斗 SHALL NOT 共享实例");
        }
    }
}
