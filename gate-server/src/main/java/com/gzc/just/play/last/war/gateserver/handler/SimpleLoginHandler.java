package com.gzc.just.play.last.war.gateserver.handler;

import java.net.InetSocketAddress;
import java.net.SocketAddress;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.auth.GateTokenService;
import com.gzc.just.play.last.war.common.connection.ConnectionServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.gateserver.connection.GateServerConnector;
import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;
import com.gzc.just.play.last.war.protobuf.gs.gstocs.GSToCS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;

/**
 * 简化的登录消息处理器
 * 处理来自Unity客户端的登录请求
 */
@MessageHandler(serverTypes = {ServerType.GATE_SERVER}, peer = MessagePeer.GC)
public class SimpleLoginHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(SimpleLoginHandler.class);

    // 登录请求的消息ID
    private static final int LOGIN_MESSAGE_ID = 8193; // eMsgToGSToCSFromGC_AskLogin

    // 登录响应的消息ID
    private static final int LOGIN_RESPONSE_ID = 5; // eMsgToGCFromGS_GCAskRet

    private final GateServerConnector gateServerConnector;

    private final GateTokenService gateTokenService;

    public SimpleLoginHandler(GateServerConnector gateServerConnector,
        GateTokenService gateTokenService) {
        this.gateServerConnector = gateServerConnector;
        this.gateTokenService = gateTokenService;
    }

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        handleMessage(message, ctx);
    }

    public void handleMessage(Object message, ChannelHandlerContext ctx) throws Exception {
        if (!(message instanceof GCToCS.Login loginRequest)) {
            LOGGER.error("Expected Login message but got: {}",
                message != null ? message.getClass().getName() : "null");
            return;
        }

        LOGGER.info("Handling login request from {} for user {}", ctx.channel().remoteAddress(),
            loginRequest.getName());

        Long sessionId = ctx.channel()
            .attr(com.gzc.just.play.last.war.common.handler.ServerAttributes.SESSION_ID).get();
        if (sessionId == null) {
            LOGGER.error("Session ID not found for connection {}", ctx.channel().remoteAddress());
            sendLoginError(ctx, 1001);
            return;
        }

        gateTokenService.validateAndBindSession(loginRequest.getName(), loginRequest.getPasswd(), sessionId,
            new LoginValidationCallback(this, loginRequest, ctx, sessionId));
    }

    /** 校验结果回调入口：由命令通道 owner 线程在读取令牌状态后调用。 */
    public void onValidationResult(GCToCS.Login loginRequest, ChannelHandlerContext ctx, Long sessionId,
        boolean ok) {
        if (!ok) {
            LOGGER.warn("Gate token validation failed for user {} session {}", loginRequest.getName(), sessionId);
            sendLoginError(ctx, 401);
            return;
        }

        ctx.channel().attr(ClientAttributes.SESSION_ID).set(sessionId);
        ctx.channel().attr(ClientAttributes.USERNAME).set(loginRequest.getName());

        try {
            GCToCS.Login enrichedLogin = enrichLoginRequest(loginRequest, ctx.channel().remoteAddress());

            GSToCS.ReportGCMsg reportMsg = GSToCS.ReportGCMsg.newBuilder()
                .setMsgid(GSToCS.MsgID.eMsgToCSFromGS_ReportGCMsg)
                .setNsid(sessionId.intValue())
                .setOthermsgid(LOGIN_MESSAGE_ID)
                .setOthermsg(enrichedLogin.toByteString())
                .build();

            gateServerConnector.getConnectionManager().sendMsg(
                ConnectionServerType.CENTRAL_SERVER,
                GSToCS.MsgID.eMsgToCSFromGS_ReportGCMsg_VALUE, // eMsgToCSFromGS_ReportGCMsg
                reportMsg);

            LOGGER.info("Forwarded Login request to Central Server for sessionId: {}", sessionId);

        } catch (Exception e) {
            LOGGER.error("Error handling login", e);
            sendLoginError(ctx, 500);
        }
    }

    /**
     * 创建登录响应消息
     * @param askId 请求的消息ID
     * @param errorCode 错误码（0表示成功，非0表示错误）
     * @return 响应消息对象
     */
    private GSToGC.AskRet createLoginResponse(int askId, int errorCode) {
        return GSToGC.AskRet.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_GCAskRet)
            .setAskid(askId)
            .setErrorcode(errorCode)
            .build();
    }

    private void sendLoginError(ChannelHandlerContext ctx, int errorCode) {
        NetUtils.sendMsg(ctx.channel(), LOGIN_RESPONSE_ID, createLoginResponse(LOGIN_MESSAGE_ID, errorCode));
    }

    private GCToCS.Login enrichLoginRequest(GCToCS.Login loginRequest, SocketAddress remoteAddress) {
        GCToCS.Login.Builder builder = loginRequest.toBuilder();
        if (remoteAddress instanceof InetSocketAddress inetSocketAddress) {
            String ip = inetSocketAddress.getAddress() != null ? inetSocketAddress.getAddress().getHostAddress()
                : inetSocketAddress.getHostString();
            if (ip != null && !ip.isBlank()) {
                builder.setIpaddress(ip);
            }
        }
        return builder.build();
    }

    @Override
    public int getMessageId() {
        return LOGIN_MESSAGE_ID;
    }

    @Override
    public String getName() {
        return "SimpleLoginHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
