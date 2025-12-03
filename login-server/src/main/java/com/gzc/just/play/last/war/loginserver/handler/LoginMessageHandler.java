package com.gzc.just.play.last.war.loginserver.handler;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.serializer.MessageDeserializer;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.loginserver.service.AuthService;
import com.gzc.just.play.last.war.protobuf.gc.GCToLS;
import com.gzc.just.play.last.war.protobuf.ls.LSToGC;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import java.util.Map;

/**
 * 登录消息处理器
 * 处理用户登录请求
 */
@Component
@MessageHandler(name = "LoginMessageHandler", serverTypes = MessageHandler.ServerType.LOGIN_SERVER)
public class LoginMessageHandler implements SimpleMessageHandler {
    private static final Logger logger = LoggerFactory.getLogger(LoginMessageHandler.class);

    @Autowired
    private AuthService authService;

    // 使用正确的登录消息ID，与C++服务器保持一致
    private static final int LOGIN = GCToLS.MsgID.eMsgToLSFromGC_AskLogin_VALUE;
    private static final int LOGINRESULT = LSToGC.MsgID.eMsgToGCFromLS_NotifyLoginResult_VALUE;

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        GCToLS.AskLogin askLogin = null;

        // 解析登录请求消息
        if (message instanceof byte[]) {
            // 从字节数组解析AskLogin消息
            askLogin = GCToLS.AskLogin.parseFrom((byte[]) message);

            if (askLogin == null) {
                logger.error("Failed to parse login message");
                sendLoginResponse(ctx, LSToGC.LoginResult.newBuilder().setResult(-1).build());
                return;
            }
        } else if (message instanceof GCToLS.AskLogin) {
            askLogin = (GCToLS.AskLogin) message;
        } else {
            logger.error("Unexpected message type: {}", message.getClass().getName());
            sendLoginResponse(ctx, LSToGC.LoginResult.newBuilder().setResult(-2).build());
            return;
        }

        // 验证登录信息
        if (askLogin.getUin() == null || askLogin.getUin().trim().isEmpty()) {
            logger.warn("Login request with empty uin");
            sendLoginResponse(ctx, LSToGC.LoginResult.newBuilder().setResult(-3).build());
            return;
        }

        if (askLogin.getSessionid() == null || askLogin.getSessionid().trim().isEmpty()) {
            logger.warn("Login request with empty sessionid for uin: {}", askLogin.getUin());
            sendLoginResponse(ctx, LSToGC.LoginResult.newBuilder().setResult(-4).build());
            return;
        }

        // 提取登录信息
        String username = askLogin.getUin();
        String token = askLogin.getSessionid();
        int platform = askLogin.getPlatform();

        // 记录登录请求
        logger.info("Login request from platform={}, uin={}", platform, username);

        // 进行登录验证
        Map<String, Object> loginResult = authService.authenticate(username, token);

        // 检查登录结果
        boolean success = (Boolean) loginResult.getOrDefault("success", false);
        String messageStr = (String) loginResult.getOrDefault("message", "Login failed");

        // 创建登录响应
        LSToGC.LoginResult response;
        if (success) {
            // 登录成功，保存用户ID到通道上下文
            Long userId = (Long) loginResult.get("userId");
            io.netty.util.AttributeKey<Long> userIdKey = io.netty.util.AttributeKey.valueOf("userId");
            ctx.channel().attr(userIdKey).set(userId);

            // 创建成功响应
            response = LSToGC.LoginResult.newBuilder().setResult(userId.intValue()).build();
            logger.info("User {} (ID: {}) logged in successfully from platform {}", username, userId, platform);
        } else {
            // 创建失败响应
            response = LSToGC.LoginResult.newBuilder().setResult(-5).build();
            logger.warn("Login failed for user: {} from platform {}: {}", username, platform, messageStr);
        }

        // 发送登录响应
        sendLoginResponse(ctx, response);
    }

    // 发送登录响应消息
    private void sendLoginResponse(ChannelHandlerContext ctx, LSToGC.LoginResult response) {
        try {
            // 确保设置消息ID
            LSToGC.LoginResult responseWithId = LSToGC.LoginResult.newBuilder()
                .mergeFrom(response)
                .setMsgid(LSToGC.MsgID.eMsgToGCFromLS_NotifyLoginResult)
                .build();
                
            // 使用 NetUtils 发送消息
            com.gzc.just.play.last.war.common.net.NetUtils.sendMsg(
                ctx.channel(), LOGINRESULT, responseWithId);

            logger.info("Sent login response: {}", responseWithId.getResult());
        } catch (Exception e) {
            logger.error("Failed to send login response", e);
        }
    }

    @Override
    public int getMessageId() {
        return LOGIN;
    }

    @Override
    public String getName() {
        return "LoginMessageHandler";
    }

    @Override
    public MessageDeserializer getDeserializer() {
        // 返回用于处理 AskLogin 消息的反序列化器
        return new MessageDeserializer() {
            @Override
            public Object deserialize(byte[] data) {
                try {
                    logger.debug("Deserializing login message with {} bytes", data.length);

                    // 使用 AskLogin.parseFrom 方法解析消息
                    return GCToLS.AskLogin.parseFrom(data);
                } catch (Exception e) {
                    logger.error("Failed to deserialize login message", e);
                    return null;
                }
            }
        };
    }

    @Override
    public Logger getLogger() {
        return logger;
    }
}