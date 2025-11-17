package com.gzc.just.play.last.war.gateserver.handler;

import com.gzc.just.play.last.war.protobuf.gc.GCToCS;
import com.gzc.just.play.last.war.protobuf.gs.GSToGC;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Handler for login messages from Unity client.
 */
public class LoginHandler {
    private static final Logger logger = LoggerFactory.getLogger(LoginHandler.class);
    
    /**
     * 处理客户端登录请求。
     * 
     * @param ctx 通道上下文
     * @param loginRequest 登录消息
     * @return 响应消息
     */
    public GSToGC.AskRet handleLogin(ChannelHandlerContext ctx, GCToCS.Login loginRequest) {
        logger.info("Handling login request from: {}", ctx.channel().remoteAddress());

        try {
            logger.info("Login request: name={}, equimentid={}", loginRequest.getName(), loginRequest.getEquimentid());
            // 简单验证：目前接受所有登录请求（后续会被实际身份验证替换）
            boolean loginSuccess = true; // 简单验证
            
            if (loginSuccess) {
                logger.info("Login successful for user: {}", loginRequest.getName());
                GSToGC.AskRet response = createLoginResponse(8193, 0); // 8193是eMsgToGSToCSFromGC_AskLogin的ID
                
                // 返回响应消息，由调用者负责发送
                return response;
            } else {
                logger.warn("Login failed for user: {}", loginRequest.getName());
                GSToGC.AskRet response = createLoginResponse(8193, 1); // 8193是eMsgToGSToCSFromGC_AskLogin的ID
                
                // 返回响应消息，由调用者负责发送
                return response;
            }
            
        } catch (Exception e) {
            logger.error("处理登录请求错误", e);
            return createLoginResponse(8193, 1); // 8193是eMsgToGSToCSFromGC_AskLogin的ID
        }
    }
    
    /**
     * 创建登录响应消息。
     * 根据协议，使用GSToGC.AskRet消息作为响应，其中askid是请求的消息ID，errorcode是错误码
     * 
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
}