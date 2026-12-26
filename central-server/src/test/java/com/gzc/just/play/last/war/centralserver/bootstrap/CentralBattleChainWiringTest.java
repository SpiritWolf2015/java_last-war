package com.gzc.just.play.last.war.centralserver.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.battle.BattleIdGenerator;
import com.gzc.just.play.last.war.centralserver.battle.BattleManager;
import com.gzc.just.play.last.war.centralserver.battle.BattleSettlementService;
import com.gzc.just.play.last.war.centralserver.connection.SceneServerRegistry;
import com.gzc.just.play.last.war.centralserver.handler.SsAskRegisteHandler;
import com.gzc.just.play.last.war.centralserver.handler.SyncAllBattleInfoHandler;
import com.gzc.just.play.last.war.centralserver.match.mgr.MatchMgr;
import com.gzc.just.play.last.war.centralserver.service.MatchmakingService;
import com.gzc.just.play.last.war.common.config.DeploymentMode;
import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;
import com.gzc.just.play.last.war.common.registry.ServiceRegistry;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

/**
 * 建战全链路装配门禁（change activate-battle-full-chain）。
 *
 * <p>复用 {@code CentralRuntimeWiringTest} 的可控装配形态：mock 服务发现 + 关闭网络自动启动 +
 * 内存 SQLite，一次 start/close 后通过反射核对注入结果，SHALL NOT 依赖真机 Nacos。</p>
 */
@DisplayName("activate-battle-full-chain：建战全链路装配门禁")
class CentralBattleChainWiringTest {

    private static final int CONFIGURED_GATE_SERVER_ID = 7;

    private static CentralRuntimeBootstrap bootstrap;

    private static MatchmakingService matchmaking;

    private static BattleManager battleManager;

    private static List<SimpleMessageHandler> handlers;

    @BeforeAll
    static void startAssembly() {
        bootstrap = new CentralRuntimeBootstrap(mock(ServiceDiscovery.class), mock(ServiceRegistry.class));
        bootstrap.start(controlledConfig(), DeploymentMode.ALL_IN_ONE);
        CentralProcessGraphEntry graphEntry = bootstrap.getGraphEntry();
        matchmaking = (MatchmakingService) field(graphEntry, "matchmakingService");
        battleManager = (BattleManager) field(graphEntry, "battleManager");
        handlers = castHandlers(field(graphEntry, "springHandlers"));
    }

    @AfterAll
    static void stopAssembly() {
        if (bootstrap != null) {
            bootstrap.close();
        }
    }

    @Test
    @DisplayName("匹配达成回调 SHALL 在 init() 后注册到 MatchMgr")
    void matchedHandlerShallBeRegistered() {
        MatchMgr matchMgr = (MatchMgr) field(matchmaking, "matchMgr");
        assertNotNull(matchMgr, "matchMgr SHALL 由启动壳注入");
        assertSame(matchmaking, field(matchMgr, "matchedHandler"),
            "init() SHALL 注册 setMatchedHandler(this)");
    }

    @Test
    @DisplayName("createBattle 前置依赖 SHALL 全部非 null（不再 NPE）")
    void createBattleDependenciesShallBeWired() {
        assertNotNull(field(matchmaking, "battleManager"));
        assertNotNull(field(matchmaking, "battleIdGenerator"));
        assertNotNull(field(matchmaking, "userStatusService"));
        assertNotNull(field(matchmaking, "mapLogicCfgManager"));
        assertNotNull(field(matchmaking, "matchMgr"));
        assertNotNull(field(matchmaking, "centralServerConnector"));
        assertNotNull(field(matchmaking, "sceneServerRegistry"));
        assertNotNull(field(matchmaking, "heroOwnershipService"));
    }

    @Test
    @DisplayName("battleId 发号器 SHALL 三处共享同一实例（D4/A7）")
    void battleIdGeneratorShallBeShared() {
        BattleIdGenerator fromMatchmaking = (BattleIdGenerator) field(matchmaking, "battleIdGenerator");
        BattleIdGenerator fromBattleManager = (BattleIdGenerator) field(battleManager, "battleIdGenerator");
        SyncAllBattleInfoHandler syncHandler = findHandler(SyncAllBattleInfoHandler.class);
        Object reconciliation = field(syncHandler, "battleReconciliationService");
        BattleIdGenerator fromReconciliation = (BattleIdGenerator) field(reconciliation, "battleIdGenerator");
        assertSame(fromMatchmaking, fromBattleManager, "MatchmakingService 与 BattleManager SHALL 共享发号器");
        assertSame(fromMatchmaking, fromReconciliation, "BattleReconciliationService SHALL 共享发号器");
    }

    @Test
    @DisplayName("SS 注册表 SHALL 注入 handler 与匹配服务，且为同一实例")
    void sceneServerRegistryShallBeShared() {
        SceneServerRegistry fromMatchmaking = (SceneServerRegistry) field(matchmaking, "sceneServerRegistry");
        SsAskRegisteHandler registeHandler = findHandler(SsAskRegisteHandler.class);
        assertSame(fromMatchmaking, field(registeHandler, "sceneServerRegistry"),
            "SsAskRegisteHandler.configure(...) SHALL 注入注册表");
        assertSame(fromMatchmaking, field(battleManager, "sceneServerRegistry"));
    }

    @Test
    @DisplayName("SS 注册请求 SHALL 真正写入实例注册表")
    void ssRegistrationShallWriteRegistry() throws Exception {
        SsAskRegisteHandler registeHandler = findHandler(SsAskRegisteHandler.class);
        SceneServerRegistry registry = (SceneServerRegistry) field(registeHandler, "sceneServerRegistry");
        // 装配门禁把命令通道替换为同线程执行，使「注册写入注册表」断言确定成立
        registeHandler.configureCommandSink((route, command) -> command.run());
        EmbeddedChannel channel = new EmbeddedChannel();
        try {
            ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);
            when(ctx.channel()).thenReturn(channel);
            SSToCS.AskRegiste request = SSToCS.AskRegiste.newBuilder()
                .setSsid(4242)
                .setIp("127.0.0.1")
                .setPort(50001)
                .build();
            registeHandler.handle(request, ctx);
            assertTrue(registry.hasInstances(), "SS 注册 SHALL 写入注册表");
            assertNotNull(registry.findChannel(4242), "注册后 SHALL 能按 ssid 取到连接");
        } finally {
            channel.finishAndReleaseAll();
        }
    }

    @Test
    @DisplayName("GSID 基准 SHALL 来自 gate.server.id 单一真值（S3）")
    void gsidShallComeFromSingleConfigKey() {
        assertEquals(CONFIGURED_GATE_SERVER_ID, field(matchmaking, "defaultGateServerId"),
            "defaultGateServerId SHALL 读取 gate.server.id");
        SsAskRegisteHandler registeHandler = findHandler(SsAskRegisteHandler.class);
        assertEquals(CONFIGURED_GATE_SERVER_ID, field(registeHandler, "baseGsId"),
            "AskRegisteRet.basegsid SHALL 来自同一配置键");
    }

    @Test
    @DisplayName("结算链 SHALL 可用：BattleManager 与 BattleSettlementService 依赖齐全")
    void settlementChainShallBeWired() {
        assertNotNull(field(battleManager, "config"));
        assertNotNull(field(battleManager, "userService"));
        assertNotNull(field(battleManager, "battleSettlementService"));
        assertNotNull(field(battleManager, "matchMgr"));
        BattleSettlementService settlement = (BattleSettlementService) field(battleManager, "battleSettlementService");
        assertNotNull(field(settlement, "userStatusService"));
        assertNotNull(field(settlement, "questManager"));
        assertNotNull(field(settlement, "battleAchievementFacade"));
        assertNotNull(field(settlement, "battleRewardProperties"));
    }

    @SuppressWarnings("unchecked")
    private static List<SimpleMessageHandler> castHandlers(Object value) {
        return (List<SimpleMessageHandler>) value;
    }

    private static <T extends SimpleMessageHandler> T findHandler(Class<T> type) {
        for (SimpleMessageHandler handler : handlers) {
            if (type.isInstance(handler)) {
                return type.cast(handler);
            }
        }
        throw new AssertionError("handler not found in springHandlers: " + type.getSimpleName());
    }

    private static Object field(Object target, String name) {
        try {
            Field f = target.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(target);
        } catch (Exception e) {
            throw new AssertionError("Failed to read field " + name + " on " + target.getClass(), e);
        }
    }

    private static ServerConfig controlledConfig() {
        return new ServerConfig(Map.of(
            "lastwar.netty.auto-start", "false",
            "sqlite.database.path", "target/central-battle-chain-wiring.db",
            "gate.server.id", String.valueOf(CONFIGURED_GATE_SERVER_ID)));
    }
}
