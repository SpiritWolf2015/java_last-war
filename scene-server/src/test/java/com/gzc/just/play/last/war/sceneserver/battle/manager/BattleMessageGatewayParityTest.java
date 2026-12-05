package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageRouter;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleMessageGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerMembershipService;

/**
 * 阶段 B 第一批：消息入站能力迁出后的行为等价性验证。
 *
 * <p>覆盖 3 参重载委托、battle 线程内同步路由、battle 线程外入队返回值透传、
 * router 空值丢弃与路由异常兜底；并以源码锁确认 {@code BattleSession} 只剩单行委托。
 */
@DisplayName("阶段 B 第一批：消息入站能力迁出后的等价性")
class BattleMessageGatewayParityTest {

    private static final String SESSION_REL =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleSession.java";

    private static final byte[] PAYLOAD = new byte[]{1, 2, 3};

    private BattleActorRuntime actorRuntime;

    private BattleMessageGatewayImpl gateway;

    @BeforeEach
    void setUp() {
        actorRuntime = mock(BattleActorRuntime.class);
        BattlePlayerMembershipService membership = mock(BattlePlayerMembershipService.class);
        when(membership.containsPlayer(anyLong())).thenReturn(true);
        gateway = new BattleMessageGatewayImpl(actorRuntime, membership, 9601L);
    }

    @Test
    @DisplayName("3 参重载委托到 4 参重载，ctx 为 null")
    void threeArgDelegatesToFourArg() {
        assertFalse(gateway.submitMessage(11L, 4001, PAYLOAD), "mock 默认返回 false SHALL 逐字透传");
        verify(actorRuntime).submitMessage(11L, 4001, PAYLOAD, null);
    }

    @Test
    @DisplayName("battle 线程内直接路由，不入队")
    void inBattleThreadRoutesSynchronously() throws Exception {
        when(actorRuntime.isRunning()).thenReturn(true);
        when(actorRuntime.isInBattleThread()).thenReturn(true);
        BattleMessageRouter router = mock(BattleMessageRouter.class);
        gateway.setBattleMessageRouter(router);

        assertTrue(gateway.submitMessage(11L, 4001, PAYLOAD));
        verify(router).route(11L, 4001, PAYLOAD, null);
        verify(actorRuntime, never()).submitMessage(anyLong(), anyInt(), any(), any());
    }

    @Test
    @DisplayName("battle 线程外入队，返回值透传")
    void outsideBattleThreadQueuesAndPassesResult() {
        when(actorRuntime.isRunning()).thenReturn(false);
        when(actorRuntime.submitMessage(eq(11L), eq(4001), eq(PAYLOAD), any())).thenReturn(true);

        assertTrue(gateway.submitMessage(11L, 4001, PAYLOAD, null));
    }

    @Test
    @DisplayName("router 未注入时丢弃消息且不抛异常")
    void nullRouterDropsMessage() {
        when(actorRuntime.isRunning()).thenReturn(true);
        when(actorRuntime.isInBattleThread()).thenReturn(true);

        assertTrue(gateway.submitMessage(11L, 4001, PAYLOAD), "同步分支 SHALL 始终返回 true");
    }

    @Test
    @DisplayName("router 抛异常时被兜底，不向调用方传播")
    void routerExceptionIsSwallowed() throws Exception {
        when(actorRuntime.isRunning()).thenReturn(true);
        when(actorRuntime.isInBattleThread()).thenReturn(true);
        BattleMessageRouter router = mock(BattleMessageRouter.class);
        doThrow(new IllegalStateException("route failed"))
            .when(router).route(anyLong(), anyInt(), any(), any());
        gateway.setBattleMessageRouter(router);

        assertTrue(gateway.submitMessage(11L, 4001, PAYLOAD));
    }

    @Test
    @DisplayName("源码锁：根对象只剩单行委托，路由实现体已迁出")
    void sourceLockFacadeOnlyDelegates() throws IOException {
        String source = Files.readString(repoRoot().resolve(SESSION_REL), StandardCharsets.UTF_8);
        assertTrue(source.contains("getCapabilityBundle().submitMessage(playerId, messageId, messageBytes, null);"),
            "B3：3 参入口 SHALL 经能力域集合转发");
        assertTrue(source.contains("return messageGateway.submitMessage(playerId, messageId, messageBytes, ctx);"),
            "4 参入口 SHALL 单行委托到承载者");
        assertTrue(source.contains("messageGateway.processBattleMessage(message);"),
            "消息处理入口 SHALL 单行委托");
        assertTrue(source.contains("messageGateway.setBattleMessageRouter(battleMessageRouter);"),
            "router setter SHALL 转发到承载者");
        assertFalse(source.contains("battleMessageRouter.route("), "路由实现体 SHALL 已迁出根对象");
        assertFalse(source.contains("private BattleMessageRouter battleMessageRouter;"),
            "router 字段 SHALL 已迁出根对象");
    }

    /** 从当前工作目录向上定位仓库根。 */
    private static Path repoRoot() {
        Path current = Paths.get("").toAbsolutePath();
        for (int i = 0; i < 4 && current != null; i++) {
            if (Files.isRegularFile(current.resolve("common/pom.xml"))
                && Files.isRegularFile(current.resolve("scene-server/pom.xml"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate repo root");
    }
}
