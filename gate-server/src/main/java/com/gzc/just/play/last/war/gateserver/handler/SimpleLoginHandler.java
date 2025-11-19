package com.gzc.just.play.last.war.gateserver.handler;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.common.serializer.ProtobufDeserializer;
import com.gzc.just.play.last.war.common.serializer.MessageDeserializer;
import com.gzc.just.play.last.war.protobuf.gc.GCToCS;
import com.gzc.just.play.last.war.protobuf.gs.GSToGC;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 简化的登录消息处理器
 * 处理来自Unity客户端的登录请求
 */
@Component
@MessageHandler(serverTypes = {MessageHandler.ServerType.GATE_SERVER})
public class SimpleLoginHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(SimpleLoginHandler.class);
    
    // 登录请求的消息ID
    private static final int LOGIN_MESSAGE_ID = GCToCS.MsgNum.eMsgToGSToCSFromGC_AskLogin_VALUE; // eMsgToGSToCSFromGC_AskLogin
    
    // 登录响应的消息ID
    private static final int LOGIN_RESPONSE_ID = GSToGC.MsgID.eMsgToGCFromGS_GCAskRet_VALUE; // eMsgToGCFromGS_GCAskRet
    
    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        handleMessage(message, ctx);
    }
    
    public void handleMessage(Object message, ChannelHandlerContext ctx) throws Exception {
        if (!(message instanceof GCToCS.Login)) {
            logger.error("Expected Login message but got: {}", 
                        message != null ? message.getClass().getName() : "null");
            return;
        }
        
        GCToCS.Login loginRequest = (GCToCS.Login) message;
        
        logger.info("Handling login request from: {}", ctx.channel().remoteAddress());
        logger.info("Login request: name={}, equimentid={}", 
                   loginRequest.getName(), loginRequest.getEquimentid());
        
        try {
            // 简单验证：目前接受所有登录请求（后续会被实际身份验证替换）
            boolean loginSuccess = true;
            
            if (loginSuccess) {
                logger.info("Login successful for user: {}", loginRequest.getName());
                GSToGC.AskRet response = createLoginResponse(LOGIN_MESSAGE_ID, 0);
                NetUtils.sendMsg(ctx.channel(), LOGIN_RESPONSE_ID, response);
                
                // 将会话ID添加到认证客户端列表
                Long sessionId = ctx.channel().attr(com.gzc.just.play.last.war.common.handler.VirtualThreadNettyServer.ServerAttributes.SESSION_ID).get();
                if (sessionId != null) {
                    // 这里可以添加到ClientConnectionHandler的authenticatedClients中
                    // 或者通过事件发布/订阅机制通知其他组件
                    logger.debug("Session authenticated: {}", sessionId);
                    
                    // 获取ClientConnectionHandler实例并添加已认证客户端
                    // 注意：这里需要通过Spring上下文获取实例或使用依赖注入
                    // 为简化处理，暂时只记录日志
                }
            } else {
                logger.warn("Login failed for user: {}", loginRequest.getName());
                GSToGC.AskRet response = createLoginResponse(LOGIN_MESSAGE_ID, 1);
                NetUtils.sendMsg(ctx.channel(), LOGIN_RESPONSE_ID, response);
            }
        } catch (Exception e) {
            logger.error("Error handling login", e);
            GSToGC.AskRet response = createLoginResponse(LOGIN_MESSAGE_ID, 1);
            NetUtils.sendMsg(ctx.channel(), LOGIN_RESPONSE_ID, response);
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
                .setAskid(askId)
                .setErrorcode(errorCode)
                .build();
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
    public MessageDeserializer getDeserializer() {
        return new ProtobufDeserializer<>(GCToCS.Login.class, LOGIN_MESSAGE_ID, bytes -> {
            try {
                return GCToCS.Login.parseFrom(bytes);
            } catch (Exception e) {
                throw new RuntimeException("Failed to parse Login message", e);
            }
        });
    }
    
    @Override
    public Logger getLogger() {
        return logger;
    }
}