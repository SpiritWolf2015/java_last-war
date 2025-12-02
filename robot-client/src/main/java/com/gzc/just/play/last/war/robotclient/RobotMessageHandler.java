package com.gzc.just.play.last.war.robotclient;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 机器人消息处理器
 */
public class RobotMessageHandler extends ChannelInboundHandlerAdapter {
    private static final Logger log = LoggerFactory.getLogger(RobotMessageHandler.class);
    
    private final NettyRobotClient robotClient;
    
    public RobotMessageHandler(NettyRobotClient robotClient) {
        this.robotClient = robotClient;
    }
    
    /**
     * 处理接收到的消息
     */
    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        if (msg instanceof ByteBuf) {
            ByteBuf byteBuf = (ByteBuf) msg;
            
            // 提取消息数据
            byte[] messageBytes = new byte[byteBuf.readableBytes()];
            byteBuf.readBytes(messageBytes);
            
            // 解析消息ID
            if (messageBytes.length < 4) {
                log.warn("Robot {} received invalid message, length too short: {}", 
                        robotClient.getRobotId(), messageBytes.length);
                return;
            }
            
            int messageId = ((messageBytes[0] & 0xFF) << 24) |
                           ((messageBytes[1] & 0xFF) << 16) |
                           ((messageBytes[2] & 0xFF) << 8) |
                           (messageBytes[3] & 0xFF);
            
            // 提取消息内容（跳过消息头4字节）
            byte[] messageContent = new byte[messageBytes.length - 4];
            System.arraycopy(messageBytes, 4, messageContent, 0, messageContent.length);
            
            log.debug("Robot {} received message: {}, length: {}", 
                    robotClient.getRobotId(), messageId, messageContent.length);
            
            // 处理不同类型的消息
            switch (messageId) {
                case 1001: // 登录响应
                    handleLoginResponse(messageContent);
                    break;
                case 1002: // 心跳响应
                    handleHeartbeatResponse(messageContent);
                    break;
                case 1003: // 移动响应
                    handleMoveResponse(messageContent);
                    break;
                case 1004: // 技能响应
                    handleSkillResponse(messageContent);
                    break;
                default:
                    log.warn("Robot {} received unknown message: {}", 
                            robotClient.getRobotId(), messageId);
                    break;
            }
        }
    }
    
    @Override
    public void channelActive(ChannelHandlerContext ctx) throws Exception {
        log.debug("Robot {} connected to server", robotClient.getRobotId());
        robotClient.setConnected(true);
    }
    
    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        log.debug("Robot {} disconnected from server", robotClient.getRobotId());
        robotClient.setConnected(false);
    }
    
    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception {
        log.error("Robot {} connection error", robotClient.getRobotId(), cause);
        robotClient.setConnected(false);
        ctx.close();
    }
    
    /**
     * 处理登录响应
     */
    private void handleLoginResponse(byte[] data) {
        // TODO: 实现登录响应处理逻辑
        log.info("Robot {} received login response", robotClient.getRobotId());
    }
    
    /**
     * 处理心跳响应
     */
    private void handleHeartbeatResponse(byte[] data) {
        // TODO: 实现心跳响应处理逻辑
        log.debug("Robot {} received heartbeat response", robotClient.getRobotId());
    }
    
    /**
     * 处理移动响应
     */
    private void handleMoveResponse(byte[] data) {
        // TODO: 实现移动响应处理逻辑
        log.debug("Robot {} received move response", robotClient.getRobotId());
    }
    
    /**
     * 处理技能响应
     */
    private void handleSkillResponse(byte[] data) {
        // TODO: 实现技能响应处理逻辑
        log.debug("Robot {} received skill response", robotClient.getRobotId());
    }
}