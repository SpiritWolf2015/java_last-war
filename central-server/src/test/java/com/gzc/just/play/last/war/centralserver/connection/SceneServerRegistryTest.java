package com.gzc.just.play.last.war.centralserver.connection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.LongSupplier;

import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * {@link SceneServerRegistry}：对齐 C++ {@code CCSKernel::GetMiniBattleNumSS()} 的选路口径
 * 与 ping 新鲜判据（{@code CSKernel_MainThread.cpp:316}）。
 */
@DisplayName("SceneServerRegistry：SS 实例选路、承载计数与 ping 新鲜判据")
class SceneServerRegistryTest {

    private static final long START_MILLIS = 1_000_000L;

    /** 可控时钟，避免用 Thread.sleep 等待 60 秒阈值。 */
    private static final class MutableClock implements LongSupplier {

        private long now;

        private MutableClock(long now) {
            this.now = now;
        }

        private void advance(long deltaMillis) {
            now += deltaMillis;
        }

        @Override
        public long getAsLong() {
            return now;
        }
    }

    @Test
    @DisplayName("取承载战斗数最小的实例")
    void leastLoadedInstanceWins() {
        SceneServerRegistry registry = new SceneServerRegistry();
        registry.register(1, new EmbeddedChannel());
        registry.register(2, new EmbeddedChannel());
        registry.addBattleNum(1, 3);
        registry.addBattleNum(2, 1);

        assertEquals(Integer.valueOf(2), registry.selectLeastLoadedSsid());
    }

    @Test
    @DisplayName("承载数相同时取先注册者（选择必须确定）")
    void tieGoesToFirstRegistered() {
        SceneServerRegistry registry = new SceneServerRegistry();
        registry.register(5, new EmbeddedChannel());
        registry.register(6, new EmbeddedChannel());
        registry.addBattleNum(5, 2);
        registry.addBattleNum(6, 2);

        assertEquals(Integer.valueOf(5), registry.selectLeastLoadedSsid());
    }

    @Test
    @DisplayName("连接不可用的实例被跳过；全部不可用时返回空")
    void inactiveChannelIsSkipped() {
        SceneServerRegistry registry = new SceneServerRegistry();
        EmbeddedChannel dead = new EmbeddedChannel();
        registry.register(1, dead);
        dead.close();

        assertNull(registry.selectLeastLoadedSsid(), "无可用实例时返回 null");
        assertNull(registry.findChannel(1), "不可用实例取不到连接");

        EmbeddedChannel alive = new EmbeddedChannel();
        registry.register(2, alive);
        assertEquals(Integer.valueOf(2), registry.selectLeastLoadedSsid());
        assertEquals(alive, registry.findChannel(2));
    }

    @Test
    @DisplayName("空注册表返回空")
    void emptyRegistryReturnsNull() {
        SceneServerRegistry registry = new SceneServerRegistry();
        assertNull(registry.selectLeastLoadedSsid());
        assertNull(registry.findChannel(null));
    }

    @Test
    @DisplayName("承载计数双向变化且不为负")
    void battleNumIsAdjustableAndNeverNegative() {
        SceneServerRegistry registry = new SceneServerRegistry();
        registry.register(1, new EmbeddedChannel());
        registry.addBattleNum(1, 2);
        assertEquals(2, registry.getBattleNum(1));
        registry.addBattleNum(1, -1);
        assertEquals(1, registry.getBattleNum(1));
        registry.addBattleNum(1, -5);
        assertEquals(0, registry.getBattleNum(1), "计数不为负");
    }

    @Test
    @DisplayName("归属为空或未登记时不动任何计数")
    void unknownOwnerDoesNotChangeAnyCount() {
        SceneServerRegistry registry = new SceneServerRegistry();
        registry.register(1, new EmbeddedChannel());
        registry.addBattleNum(null, 5);
        registry.addBattleNum(99, 5);
        assertEquals(0, registry.getBattleNum(1));
        assertEquals(0, registry.getBattleNum(99));
    }

    @Test
    @DisplayName("重新注册保留承载计数")
    void reregisterKeepsBattleNum() {
        SceneServerRegistry registry = new SceneServerRegistry();
        registry.register(1, new EmbeddedChannel());
        registry.addBattleNum(1, 4);
        registry.register(1, new EmbeddedChannel());
        assertEquals(4, registry.getBattleNum(1));
        assertNotNull(registry.findChannel(1));
    }

    @Test
    @DisplayName("Scenario 1.3：登记即视为新鲜，首次 ping 前可被选中")
    void scenario1_3_registeredInstanceIsFreshBeforeFirstPing() {
        SceneServerRegistry registry = new SceneServerRegistry(new MutableClock(START_MILLIS));
        registry.register(1, new EmbeddedChannel());

        assertEquals(Integer.valueOf(1), registry.selectLeastLoadedSsid());
    }

    @Test
    @DisplayName("Scenario 2.1：假死实例被跳过，新鲜实例被选中（连接仍报告活跃）")
    void scenario2_1_staleInstanceIsSkipped() {
        MutableClock clock = new MutableClock(START_MILLIS);
        SceneServerRegistry registry = new SceneServerRegistry(clock);
        EmbeddedChannel channel1 = new EmbeddedChannel();
        EmbeddedChannel channel2 = new EmbeddedChannel();
        registry.register(1, channel1);
        registry.register(2, channel2);
        registry.addBattleNum(2, 5);

        clock.advance(SceneServerRegistryConsts.SS_PING_STALE_THRESHOLD_MILLIS + 1);
        registry.touchPing(2);

        assertTrue(channel1.isActive() && channel2.isActive(), "两台连接都仍报告为活跃");
        assertEquals(Integer.valueOf(2), registry.selectLeastLoadedSsid(),
            "1 承载更少但超过阈值未 ping，SHALL 被跳过");
    }

    @Test
    @DisplayName("Scenario 2.2：全部不新鲜时返回无可用实例")
    void scenario2_2_allStaleReturnsNoInstance() {
        MutableClock clock = new MutableClock(START_MILLIS);
        SceneServerRegistry registry = new SceneServerRegistry(clock);
        registry.register(1, new EmbeddedChannel());
        registry.register(2, new EmbeddedChannel());

        clock.advance(SceneServerRegistryConsts.SS_PING_STALE_THRESHOLD_MILLIS + 1);

        assertNull(registry.selectLeastLoadedSsid(), "SHALL NOT 退回任意一台实例");
    }

    @Test
    @DisplayName("Scenario 2.3：阈值是心跳周期的两倍而非固定 20 秒")
    void scenario2_3_thresholdIsTwoHeartbeatPeriods() {
        assertEquals(60_000L, SceneServerRegistryConsts.SS_PING_STALE_THRESHOLD_MILLIS);
        assertEquals(2 * 30_000L, SceneServerRegistryConsts.SS_PING_STALE_THRESHOLD_MILLIS,
            "Java 心跳周期 30 秒，阈值按 C++ 的两倍形态调足为 60 秒");

        MutableClock clock = new MutableClock(START_MILLIS);
        SceneServerRegistry registry = new SceneServerRegistry(clock);
        registry.register(1, new EmbeddedChannel());
        clock.advance(20_000L);

        assertEquals(Integer.valueOf(1), registry.selectLeastLoadedSsid(),
            "20 秒前 ping 过但仍在 60 秒内，SHALL 视为新鲜");
    }

    @Test
    @DisplayName("Scenario 2.4：判据只作用于选路，按已选定实例取连接不受新鲜度影响")
    void scenario2_4_findChannelIgnoresFreshness() {
        MutableClock clock = new MutableClock(START_MILLIS);
        SceneServerRegistry registry = new SceneServerRegistry(clock);
        EmbeddedChannel channel = new EmbeddedChannel();
        registry.register(1, channel);

        clock.advance(SceneServerRegistryConsts.SS_PING_STALE_THRESHOLD_MILLIS * 2);

        assertNull(registry.selectLeastLoadedSsid());
        assertEquals(channel, registry.findChannel(1), "取连接 SHALL 只按连接可用性判定");
    }
}
