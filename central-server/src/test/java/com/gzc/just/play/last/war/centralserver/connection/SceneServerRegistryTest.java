package com.gzc.just.play.last.war.centralserver.connection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * {@link SceneServerRegistry}：对齐 C++ {@code CCSKernel::GetMiniBattleNumSS()} 的选路口径。
 */
@DisplayName("SceneServerRegistry：SS 实例选路与承载计数")
class SceneServerRegistryTest {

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
}
