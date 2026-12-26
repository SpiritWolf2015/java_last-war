package com.gzc.just.play.last.war.centralserver.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.LongSupplier;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.connection.SceneServerIdentity;
import com.gzc.just.play.last.war.centralserver.connection.SceneServerRegistry;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

/**
 * change register-central-battle-chain-residual-gaps 的 S1 / S2 语义锁。
 *
 * <p>真红破坏点：删除 {@code CentralRuntimeBootstrap} 的
 * {@code ssHeartbeatHandler.configure(sceneServerRegistry)}，或恢复
 * {@code SsToCsHeartbeatHandler} 的 {@code sceneServerRegistry != null} 短路时
 * 本类 SHALL FAIL。</p>
 */
@DisplayName("register-central-battle-chain-residual-gaps S1/S2：SS 心跳注册表接线")
class SsHeartbeatRegistryWiringTest {

    private static final long START_MILLIS = 1_000_000L;

    private static final String BOOTSTRAP =
        "src/main/java/com/gzc/just/play/last/war/centralserver/bootstrap/CentralRuntimeBootstrap.java";

    private static final String HANDLER =
        "src/main/java/com/gzc/just/play/last/war/centralserver/handler/SsToCsHeartbeatHandler.java";

    @Test
    @DisplayName("S1 心跳 SHALL 刷新 ping 新鲜时间，60s 阈值内实例仍可选")
    void s1_heartbeatShallKeepInstanceSelectable() throws Exception {
        MutableClock clock = new MutableClock(START_MILLIS);
        SceneServerRegistry registry = new SceneServerRegistry(clock);
        EmbeddedChannel channel = new EmbeddedChannel();
        try {
            SceneServerIdentity.writeSsid(channel, 7);
            registry.register(7, channel);
            clock.set(START_MILLIS + 59_000L);
            assertEquals(Integer.valueOf(7), registry.selectLeastLoadedSsid(), "59s 时实例仍应可选");

            SsToCsHeartbeatHandler handler = new SsToCsHeartbeatHandler();
            handler.configure(registry);
            handler.configureCommandSink((route, command) -> command.run());
            ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);
            when(ctx.channel()).thenReturn(channel);
            handler.handle(SSToCS.AskPing.newBuilder().build(), ctx);

            clock.set(START_MILLIS + 62_000L);
            assertEquals(Integer.valueOf(7), registry.selectLeastLoadedSsid(),
                "破坏点：touchPing 未刷新时 62s 已超 60s 阈值，本断言 FAIL");
        } finally {
            channel.finishAndReleaseAll();
        }
    }

    @Test
    @DisplayName("S2 真红锚点：心跳接线回退 SHALL 被拒绝")
    void s2_redWhenHeartbeatWiringReverts() throws IOException {
        assertTrue(read(BOOTSTRAP).contains("ssHeartbeatHandler.configure(sceneServerRegistry)"),
            "破坏点：删除 bootstrap 的 configure 调用时本断言 FAIL");
        assertFalse(read(HANDLER).contains("sceneServerRegistry != null"),
            "破坏点：恢复 != null 静默短路时本断言 FAIL");
    }

    private static String read(String rel) throws IOException {
        Path direct = Path.of(rel);
        if (Files.exists(direct)) {
            return Files.readString(direct, StandardCharsets.UTF_8);
        }
        return Files.readString(Path.of("central-server").resolve(rel), StandardCharsets.UTF_8);
    }

    /** 可控时钟：{@code SceneServerRegistry} 的 LongSupplier 注入点（src/test 豁免热更形态门禁）。 */
    private static final class MutableClock implements LongSupplier {

        private long now;

        private MutableClock(long now) {
            this.now = now;
        }

        private void set(long now) {
            this.now = now;
        }

        @Override
        public long getAsLong() {
            return now;
        }
    }
}
