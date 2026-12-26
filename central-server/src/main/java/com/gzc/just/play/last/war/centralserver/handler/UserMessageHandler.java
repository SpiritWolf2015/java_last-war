package com.gzc.just.play.last.war.centralserver.handler;

import java.util.Map;
import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.global.DispatchCommandSink;
import com.gzc.just.play.last.war.centralserver.service.UserStatusService;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;

/**

 * 用户消息处理器

 * 处理用户相关的消息，如获取用户信息、更新用户状态等

 */
public class UserMessageHandler implements SimpleMessageHandler, UserMessageOwnerSink {

    private static final Logger LOGGER = LoggerFactory.getLogger(UserMessageHandler.class);

    @Inject
    UserStatusService userService;

    private DispatchCommandSink commandSink;

    /**
     * 显式注入用户状态服务，替代容器对字段的隐式注入。
     *
     * @param userService 用户状态服务
     */
    public void configure(UserStatusService userService) {
        this.userService = userService;
    }

    /**
     * 注入全局 actor 命令通道，由图初始化后显式调用。
     *
     * @param commandSink 把命令送入全局 actor 队列的窄回调
     */
    public void configureCommandSink(DispatchCommandSink commandSink) {
        this.commandSink = commandSink;
    }

    private static final int USER_MESSAGE = 3002;

    @Override

    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {

        // 从上下文中获取玩家ID

        io.netty.util.AttributeKey<Long> playerIdKey = io.netty.util.AttributeKey.valueOf("playerId");

        Long playerId = ctx.channel().attr(playerIdKey).get();

        if (playerId == null) {

            LOGGER.error("Player ID not found in context, cannot process user message");

            return;

        }

        // 连接线程只取玩家ID并投递具名命令，用户状态读写 SHALL 在全局 actor 线程发生
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：SS/GS/GC 入站连接虚拟线程 → 进程全局 actor
        commandSink.accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new UserMessageCommand(this, playerId, message, ctx));
    }

    @Override
    public void handleInOwnerThread(Long playerId, Object message, ChannelHandlerContext ctx) {
        // 从消息中解析操作类型
        String operation = extractOperation(message);

        if ("getUserInfo".equals(operation)) {
            handleGetUserInfo(playerId, ctx);
        } else if ("updateUserStatus".equals(operation)) {
            handleUpdateUserStatus(playerId, message, ctx);
        } else if ("getOnlineFriends".equals(operation)) {
            handleGetOnlineFriends(playerId, ctx);
        } else {
            LOGGER.warn("Unknown user operation: {}", operation);
        }
    }

    /**

     * 处理获取用户信息请求

     */
    private void handleGetUserInfo(Long playerId, ChannelHandlerContext ctx) {

        // 获取用户信息

        Map<String, Object> userInfo = userService.getUserInfo(playerId);

        // 发送用户信息响应

        if (userInfo != null) {

            sendUserInfoResponse(ctx, userInfo, true, "User info retrieved successfully");

            LOGGER.info("Retrieved info for user: {}", playerId);

        } else {

            sendUserInfoResponse(ctx, null, false, "User not found: " + playerId);

            LOGGER.warn("User not found: {}", playerId);

        }

    }

    /**

     * 处理更新用户状态请求

     */
    private void handleUpdateUserStatus(Long playerId, Object message, ChannelHandlerContext ctx) {

        // 从消息中解析状态信息

        Map<String, Object> statusInfo = extractStatusInfo(message);

        // 更新用户状态

        if (userService.updateUserStatus(playerId, statusInfo)) {

            sendUpdateStatusResponse(ctx, true, "User status updated successfully");

            LOGGER.info("Updated status for user: {}", playerId);

        } else {

            sendUpdateStatusResponse(ctx, false, "Failed to update user status");

            LOGGER.warn("Failed to update status for user: {}", playerId);

        }

    }

    /**

     * 处理获取在线好友请求

     */
    private void handleGetOnlineFriends(Long playerId, ChannelHandlerContext ctx) {

        // 获取在线好友列表

        Map<Long, Map<String, Object>> onlineFriends = userService.getOnlineFriends(playerId);

        // 发送在线好友列表响应

        sendOnlineFriendsResponse(ctx, onlineFriends, true, "Online friends retrieved successfully");

        LOGGER.info("Retrieved {} online friends for user: {}", onlineFriends.size(), playerId);

    }

    private String extractOperation(Object message) {

        // 实际实现中应该从消息对象中解析操作类型

        // 这里返回示例值

        return "getUserInfo";

    }

    private Map<String, Object> extractStatusInfo(Object message) {

        // 实际实现中应该从消息对象中解析状态信息

        // 这里返回示例值

        return Map.of(

            "status", "online",

            "location", "lobby",

            "gameMode", "normal"

        );

    }

    private void sendUserInfoResponse(ChannelHandlerContext ctx, Map<String, Object> userInfo,

        boolean success, String message) {

        // 实际实现中应该构造并发送用户信息响应消息

        LOGGER.info("Sending user info response: success={}, message={}", success, message);

        // 示例：打印用户信息内容（实际实现中应该将信息序列化为响应消息）

        if (success && userInfo != null) {

            LOGGER.debug("User info content:");

            for (Map.Entry<String, Object> entry : userInfo.entrySet()) {

                LOGGER.debug("{}: {}", entry.getKey(), entry.getValue());

            }

        }

    }

    private void sendUpdateStatusResponse(ChannelHandlerContext ctx, boolean success, String message) {

        // 实际实现中应该构造并发送更新状态响应消息

        LOGGER.info("Sending update status response: success={}, message={}", success, message);

    }

    private void sendOnlineFriendsResponse(ChannelHandlerContext ctx, Map<Long, Map<String, Object>> onlineFriends,

        boolean success, String message) {

        // 实际实现中应该构造并发送在线好友响应消息

        LOGGER.info("Sending online friends response: success={}, message={}, friendCount={}",

            success, message, onlineFriends.size());

        // 示例：打印在线好友内容（实际实现中应该将列表序列化为响应消息）

        if (success && !onlineFriends.isEmpty()) {

            LOGGER.debug("Online friends content:");

            for (Map.Entry<Long, Map<String, Object>> entry : onlineFriends.entrySet()) {

                LOGGER.debug("Friend ID: {}, Info: {}", entry.getKey(), entry.getValue());

            }

        }

    }

    @Override

    public int getMessageId() {

        return USER_MESSAGE;

    }

    @Override

    public String getName() {

        return "UserMessageHandler";

    }

    @Override

    public Logger getLogger() {

        return LOGGER;

    }

}
