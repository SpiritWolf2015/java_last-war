package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import io.netty.channel.Channel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.compat.ReflectionTestUtils;
import com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoServices;
import com.gzc.just.play.last.war.sceneserver.bootstrap.SceneProcessConfig;
import com.gzc.just.play.last.war.sceneserver.config.SceneRuntimeConfiguration;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerInfo;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.process.BattleSessionRegistry;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.process.UserNetRegistry;

/**
 * 覆盖：战斗移动同步回推的 Gate 出口 SHALL 由显式工厂构造注入，单播 SHALL 真的投递。
 */
class BattleMoveSyncOutboundWiringTest {

    private final SceneRuntimeConfiguration runtimeConfig = new SceneRuntimeConfiguration();

    @Test
    @DisplayName("工厂构造的 EnhancedBattleSessionManager SHALL 持有注入的 GateServerManager")
    void factoryInjectsGateServerManager() {
        GateServerManager gate = mock(GateServerManager.class);
        EnhancedBattleSessionManager manager = newManager(gate, new UserNetRegistry());

        assertSame(gate, ReflectionTestUtils.getField(manager, "gateServerManager"));
    }

    @Test
    @DisplayName("启动壳 SHALL 把 gateServerManager 显式传入工厂")
    void bootstrapExplicitlyPassesGateServerManager() throws Exception {
        Path source = Path.of("src/main/java/com/gzc/just/play/last/war/sceneserver/bootstrap/"
            + "SceneRuntimeBootstrap.java");
        String text = Files.readString(source, StandardCharsets.UTF_8).replace("\r\n", "\n");

        assertTrue(text.contains("enhancedBattleSessionManager(sessionRegistry, battleSessionRuntimeFactory, "
            + "userNetRegistry,\n                gateServerManager)"),
            "启动壳应按 A2 显式构造注入，SHALL NOT 依赖 setter 桥接或容器反查");
    }

    @Test
    @DisplayName("移动同步单播 SHALL 投递到 Gate channel")
    void sendToUserDeliversRunState() {
        GateServerManager gate = mock(GateServerManager.class);
        GateServerInfo gateInfo = mock(GateServerInfo.class);
        Channel channel = mock(Channel.class);
        when(channel.isActive()).thenReturn(true);
        when(gateInfo.getChannel()).thenReturn(channel);
        when(gate.getGateServer(1)).thenReturn(gateInfo);

        UserNetRegistry netRegistry = new UserNetRegistry();
        netRegistry.updateUserNetInfo(1L, 1, 1156);
        EnhancedBattleSessionManager manager = newManager(gate, netRegistry);

        assertTrue(manager.sendToUser(1L, 15, new byte[]{1, 2, 3}), "移动同步单播应投递成功");
        verify(gate).sendToGateServer(eq(channel),
            eq(SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE), any(byte[].class));
    }

    private EnhancedBattleSessionManager newManager(GateServerManager gate, UserNetRegistry netRegistry) {
        return runtimeConfig.enhancedBattleSessionManager(new BattleSessionRegistry(BattleInfoServices.SERVICE),
            new BattleSessionRuntimeFactory(new SceneProcessConfig(), BattleInfoServices.SERVICE), netRegistry, gate);
    }
}
