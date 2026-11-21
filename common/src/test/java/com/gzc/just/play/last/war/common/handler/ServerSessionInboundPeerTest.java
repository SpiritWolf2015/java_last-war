package com.gzc.just.play.last.war.common.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;

/**
 * 入站发送方判定：端口固定 > 连接登记 > 候选列表。
 *
 * 8193 同时是 GSToCS.AskPing(GS→CS) 与 SSToCS.AskPing(SS→CS)，8194 的 GS/SS 两个
 * AskRegiste 字段布局也完全相同；单端口上无法区分，因此对齐 C++ 的 SSPort / GSPort，
 * 由监听端口固定发送方。
 */
@DisplayName("ServerSession：入站发送方判定")
class ServerSessionInboundPeerTest {

    private static final VirtualThreadServerFramework.ServerType CENTRAL =
        VirtualThreadServerFramework.ServerType.CENTRAL_SERVER;

    /** 免构造实例：构造器会启动虚拟线程，这里只需调用纯函数真实实现。 */
    private final ServerSession session = mock(ServerSession.class, CALLS_REAL_METHODS);

    @Test
    @DisplayName("端口固定 SHALL 优先级最高，盖过登记值与候选")
    void fixedByPortWins() {
        assertEquals(List.of(MessageHandler.MessagePeer.GS),
            session.resolveInboundPeers(CENTRAL, MessageHandler.MessagePeer.GS, MessageHandler.MessagePeer.SS));
        assertEquals(List.of(MessageHandler.MessagePeer.SS),
            session.resolveInboundPeers(CENTRAL, MessageHandler.MessagePeer.SS, MessageHandler.MessagePeer.GS));
    }

    @Test
    @DisplayName("未固定端口时，登记为 GS / SS SHALL 各用各的，不回退到候选")
    void registeredWinsWhenNotFixed() {
        assertEquals(List.of(MessageHandler.MessagePeer.GS),
            session.resolveInboundPeers(CENTRAL, null, MessageHandler.MessagePeer.GS));
        assertEquals(List.of(MessageHandler.MessagePeer.SS),
            session.resolveInboundPeers(CENTRAL, null, MessageHandler.MessagePeer.SS));
    }

    @Test
    @DisplayName("未固定也未登记 SHALL 回退到候选列表，取值不变")
    void fallsBackToCandidates() {
        assertEquals(List.of(MessageHandler.MessagePeer.GS, MessageHandler.MessagePeer.SS),
            session.resolveInboundPeers(CENTRAL, null, null), "CentralServer 候选 = [GS, SS]");
        assertEquals(List.of(MessageHandler.MessagePeer.GS, MessageHandler.MessagePeer.CS),
            session.resolveInboundPeers(VirtualThreadServerFramework.ServerType.SCENE_SERVER, null, null),
            "SceneServer 候选 = [GS, CS]");
        assertEquals(List.of(MessageHandler.MessagePeer.GC),
            session.resolveInboundPeers(VirtualThreadServerFramework.ServerType.GATE_SERVER, null, null),
            "GateServer 候选 = [GC]");
    }
}
