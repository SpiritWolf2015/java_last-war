package com.gzc.just.play.last.war.centralserver.handler;

import com.google.protobuf.ByteString;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.centralserver.service.MatchmakingService;
import com.gzc.just.play.last.war.centralserver.service.UserStatusService;
import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;
import com.gzc.just.play.last.war.protobuf.gs.gstocs.GSToCS;

@Component("centralReportGCMsgHandler")
@MessageHandler(name = "CentralReportGCMsgHandler", serverTypes = MessageHandler.ServerType.CENTRAL_SERVER,
    peer = MessageHandler.MessagePeer.GS)
public class ReportGCMsgHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(ReportGCMsgHandler.class);

    private static final int MSG_ID_ASK_LOGIN = 8193;

    private static final int MSG_ID_COMPLETE_INFO = 8195;

    private static final int MSG_ID_CREATE_MATCH_TEAM = 8280;

    private static final int MSG_ID_START_MATCH = 8284;

    private static final int MSG_ID_STOP_MATCH = 8285;

    private static final int MSG_ID_REQUEST_MATCH_TEAM_LIST = 8287;

    @Autowired
    private UserStatusService userStatusService;

    @Autowired
    private MatchmakingService matchmakingService;

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        GSToCS.ReportGCMsg reportMsg = null;
        if (message instanceof byte[]) {
            reportMsg = GSToCS.ReportGCMsg.parseFrom((byte[]) message);
        } else if (message instanceof GSToCS.ReportGCMsg) {
            reportMsg = (GSToCS.ReportGCMsg) message;
        }

        if (reportMsg == null) {
            LOGGER.error("Failed to parse ReportGCMsg");
            return;
        }

        int nsid = reportMsg.getNsid();
        int otherMsgId = reportMsg.getOthermsgid();
        ByteString otherMsg = reportMsg.getOthermsg();

        switch (otherMsgId) {
            case MSG_ID_ASK_LOGIN:
                handleAskLogin(nsid, otherMsg, ctx);
                break;
            case MSG_ID_COMPLETE_INFO:
                handleCompleteInfo(nsid, otherMsg, ctx);
                break;
            case MSG_ID_CREATE_MATCH_TEAM:
                handleCreateMatchTeam(nsid, otherMsg, ctx);
                break;
            case MSG_ID_START_MATCH:
                handleStartMatch(nsid, otherMsg, ctx);
                break;
            case MSG_ID_STOP_MATCH:
                handleStopMatch(nsid, otherMsg, ctx);
                break;
            case MSG_ID_REQUEST_MATCH_TEAM_LIST:
                handleRequestMatchTeamList(nsid, otherMsg, ctx);
                break;
            default:
                LOGGER.debug("Received forwarded message {} from Gate for nsid {}", otherMsgId, nsid);
                break;
        }
    }

    private void handleAskLogin(int nsid, ByteString otherMsg, ChannelHandlerContext ctx) {
        try {
            GCToCS.Login login = GCToCS.Login.parseFrom(otherMsg);
            userStatusService.handleUserLogin(nsid, login, ctx);
        } catch (Exception e) {
            LOGGER.error("Failed to parse inner Login message", e);
        }
    }

    private void handleCompleteInfo(int nsid, ByteString otherMsg, ChannelHandlerContext ctx) {
        try {
            GCToCS.CompleteInfo completeInfo = GCToCS.CompleteInfo.parseFrom(otherMsg);
            userStatusService.handleCompleteUserInfo(nsid, completeInfo, ctx);
        } catch (Exception e) {
            LOGGER.error("Failed to parse CompleteInfo message", e);
        }
    }

    private void handleCreateMatchTeam(int nsid, ByteString otherMsg, ChannelHandlerContext ctx) {
        try {
            GCToCS.AskCreateMatchTeam createMatch = GCToCS.AskCreateMatchTeam.parseFrom(otherMsg);
            matchmakingService.handleCreateMatchTeam(nsid, createMatch, ctx);
        } catch (Exception e) {
            LOGGER.error("Failed to parse AskCreateMatchTeam message", e);
        }
    }

    private void handleStartMatch(int nsid, ByteString otherMsg, ChannelHandlerContext ctx) {
        try {
            GCToCS.AskStartMatch startMatch = GCToCS.AskStartMatch.parseFrom(otherMsg);
            matchmakingService.handleStartMatch(nsid, startMatch, ctx);
        } catch (Exception e) {
            LOGGER.error("Failed to parse AskStartMatch message", e);
        }
    }

    private void handleStopMatch(int nsid, ByteString otherMsg, ChannelHandlerContext ctx) {
        try {
            GCToCS.AskStopMatch stopMatch = GCToCS.AskStopMatch.parseFrom(otherMsg);
            matchmakingService.handleStopMatch(nsid, stopMatch, ctx);
        } catch (Exception e) {
            LOGGER.error("Failed to parse AskStopMatch message", e);
        }
    }

    private void handleRequestMatchTeamList(int nsid, ByteString otherMsg, ChannelHandlerContext ctx) {
        try {
            GCToCS.RequestMatchTeamList request = GCToCS.RequestMatchTeamList.parseFrom(otherMsg);
            matchmakingService.handleRequestMatchTeamList(nsid, request, ctx);
        } catch (Exception e) {
            LOGGER.error("Failed to parse RequestMatchTeamList message", e);
        }
    }

    @Override
    public int getMessageId() {
        return 8195; // eMsgToCSFromGS_ReportGCMsg
    }

    @Override
    public String getName() {
        return "ReportGCMsgHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
