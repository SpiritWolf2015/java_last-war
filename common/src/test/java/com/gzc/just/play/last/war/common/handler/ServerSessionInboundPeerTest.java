package com.gzc.just.play.last.war.common.handler;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 入站发送方判定：登记优先、候选兜底。
 *
 * 8193 同时是 GSToCS.AskPing(GS→CS) 与 SSToCS.AskPing(SS→CS)，仅靠候选列表
 * （CentralServer → [GS, SS]）会永远命中排在前面的 GS，SS→CS 的心跳会被误投。
 * 登记（AskRegiste）后 ServerSession 直接用登记的 peer。
 */
@DisplayName("ServerSession：入站发送方判定")
class ServerSessionInboundPeerTest {

    private static final VirtualThreadServerFramework.ServerType CENTRAL =
            VirtualThreadServerFramework.ServerType.CENTRAL_SERVER;

    @Test
    @DisplayName("登记为 GS 后 SHALL 只用 GS，不回退到候选")
    void registeredGsWins() {
        assertEquals(List.of(MessageHandler.MessagePeer.GS),
                ServerSession.resolveInboundPeers(CENTRAL, MessageHandler.MessagePeer.GS));
    }

    @Test
    @DisplayName("登记为 SS 后 SHALL 只用 SS，不回退到候选（8193 不再误投给 GS）")
    void registeredSsWins() {
        assertEquals(List.of(MessageHandler.MessagePeer.SS),
                ServerSession.resolveInboundPeers(CENTRAL, MessageHandler.MessagePeer.SS));
    }

    @Test
    @DisplayName("未登记 SHALL 回退到候选列表，取值不变")
    void fallsBackToCandidates() {
        assertEquals(List.of(MessageHandler.MessagePeer.GS, MessageHandler.MessagePeer.SS),
                ServerSession.resolveInboundPeers(CENTRAL, null), "CentralServer 候选 = [GS, SS]");
        assertEquals(List.of(MessageHandler.MessagePeer.GS, MessageHandler.MessagePeer.CS),
                ServerSession.resolveInboundPeers(VirtualThreadServerFramework.ServerType.SCENE_SERVER, null),
                "SceneServer 候选 = [GS, CS]");
        assertEquals(List.of(MessageHandler.MessagePeer.GC),
                ServerSession.resolveInboundPeers(VirtualThreadServerFramework.ServerType.GATE_SERVER, null),
                "GateServer 候选 = [GC]");
    }
}
