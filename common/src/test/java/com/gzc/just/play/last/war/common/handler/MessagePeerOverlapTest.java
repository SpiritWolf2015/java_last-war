package com.gzc.just.play.last.war.common.handler;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;

/**
 * 登记并锁定各服务器已知的「不同发送方 proto 之间」的 msgId 数值重叠。
 *
 * 重叠是 proto 层面的既定事实，数值不可改（客户端已出包）。按发送方分表之后它们不再互相覆盖，
 * 但必须显式登记，避免有人按其中一侧的语义新增 handler 时重演 SceneServer 16387 事故。
 */
@DisplayName("已知 msgId 数值重叠登记（按发送方）")
class MessagePeerOverlapTest {

    /** SceneServer 接收：GSToSS(16384~16388) / CSToSS(16384~16502) / GCToSS(16385~16550) */
    private static final int[] SCENE_OVERLAP = {16385, 16386, 16387, 16388};

    /** CentralServer 接收：GSToCS(8192~8200) / SSToCS(8192~8500) / GCToCS(8191~8503) */
    private static final int[] CENTRAL_OVERLAP = {8193, 8194, 8195, 8196, 8197};

    /** LoginServer 接收：GCToLS(40960/40961/40970) / BSToLS(40960/40961/40962) */
    private static final int[] LOGIN_OVERLAP = {40960, 40961};

    /** BalanceServer 接收：GCToBS(32768~33000) / GSToBS(32768~32800) / LSToBS(32768~32800) */
    private static final int[] BALANCE_OVERLAP = {32768, 32769, 32770};

    private static final MessageHandler.MessagePeer[] PEERS = {
            MessageHandler.MessagePeer.GC,
            MessageHandler.MessagePeer.GS,
            MessageHandler.MessagePeer.CS,
            MessageHandler.MessagePeer.SS,
            MessageHandler.MessagePeer.BS,
            MessageHandler.MessagePeer.LS
    };

    @Test
    @DisplayName("重叠值 SHALL 在不同发送方下共存，互不覆盖")
    void overlapValuesCoexistAcrossPeers() {
        MessageHandlerManager manager =
                new MessageHandlerManager(VirtualThreadServerFramework.ServerType.SCENE_SERVER);

        for (int[] group : new int[][] {SCENE_OVERLAP, CENTRAL_OVERLAP, LOGIN_OVERLAP, BALANCE_OVERLAP}) {
            for (int msgId : group) {
                for (MessageHandler.MessagePeer peer : PEERS) {
                    FakeHandler h = new FakeHandler(msgId, peer.name().toLowerCase() + "-" + msgId, peer);
                    assertDoesNotThrow(() -> manager.registerHandler(h),
                            "msgId " + msgId + " 在 " + peer + " 下注册不应失败或覆盖其他发送方");
                    assertSame(h, manager.getHandler(msgId, peer),
                            "msgId " + msgId + " 在 " + peer + " 下的 handler 不应被其他发送方覆盖");
                }
            }
        }
    }

    @Test
    @DisplayName("同一发送方内 SHALL 仍保持唯一（重叠不构成冲突豁免）")
    void samePeerStillUnique() {
        MessageHandlerManager manager =
                new MessageHandlerManager(VirtualThreadServerFramework.ServerType.SCENE_SERVER);
        manager.registerHandler(new FakeHandler(16387, "SceneReportGCMsgHandler", MessageHandler.MessagePeer.GS));

        assertThrows(IllegalStateException.class, () -> manager.registerHandler(
                new FakeHandler(16387, "AnotherHandlerClaimingGsToSs16387", MessageHandler.MessagePeer.GS)));
    }

    @Test
    @DisplayName("CSToSS.NotifyUserInfo 与 GSToSS.ReportGCMsg 同为 16387 SHALL 互不干扰")
    void csToSsAndGsToSsShare16387WithoutConflict() {
        MessageHandlerManager manager =
                new MessageHandlerManager(VirtualThreadServerFramework.ServerType.SCENE_SERVER);
        FakeHandler reportGc = new FakeHandler(16387, "SceneReportGCMsgHandler", MessageHandler.MessagePeer.GS);
        FakeHandler notifyUserInfo = new FakeHandler(16387, "NotifyUserInfoHandler", MessageHandler.MessagePeer.CS);

        assertDoesNotThrow(() -> manager.registerHandler(reportGc));
        assertDoesNotThrow(() -> manager.registerHandler(notifyUserInfo));

        assertSame(reportGc, manager.getHandler(16387, MessageHandler.MessagePeer.GS));
        assertSame(notifyUserInfo, manager.getHandler(16387, MessageHandler.MessagePeer.CS));
    }

    @Test
    @DisplayName("重叠审计 SHALL 正常执行且不抛异常")
    void auditRunsWithoutError() {
        MessageHandlerManager manager =
                new MessageHandlerManager(VirtualThreadServerFramework.ServerType.SCENE_SERVER);
        manager.registerHandler(new FakeHandler(16387, "gs-16387", MessageHandler.MessagePeer.GS));
        manager.registerHandler(new FakeHandler(16387, "cs-16387", MessageHandler.MessagePeer.CS));

        assertDoesNotThrow(manager::auditPeerOverlaps);
    }

    private static final class FakeHandler implements SimpleMessageHandler {
        private static final Logger LOGGER = LoggerFactory.getLogger(FakeHandler.class);
        private final int msgId;
        private final String name;
        private final MessageHandler.MessagePeer peer;

        private FakeHandler(int msgId, String name, MessageHandler.MessagePeer peer) {
            this.msgId = msgId;
            this.name = name;
            this.peer = peer;
        }

        @Override
        public void handle(Object message, ChannelHandlerContext ctx) {
            // 测试用桩
        }

        @Override
        public int getMessageId() {
            return msgId;
        }

        @Override
        public MessageHandler.MessagePeer getMessagePeer() {
            return peer;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public Logger getLogger() {
            return LOGGER;
        }
    }
}
