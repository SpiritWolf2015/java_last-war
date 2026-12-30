package com.gzc.just.play.last.war.sceneserver.service;

import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.sceneserver.util.BattleMessageParser;

/**
 * 战斗消息路由服务
 * 负责将消息路由到正确的处理组件：BattleSession 或 VirtualThreadServerFramework
 */
public class BattleMessageRoutingService implements ProcessService {
    private static final Logger LOGGER = LoggerFactory.getLogger(BattleMessageRoutingService.class);

    BattleMessageParser battleMessageParser;

    BattleMessageService battleMessageService;

    /** 兼容历史测试：单测直接 new 本类后通过反射注入依赖。 */
    public BattleMessageRoutingService() {
    }

    /** 由编译期子图经 {@code @BindsInstance} 绑定的运行期依赖构造注入。 */
    @Inject
    public BattleMessageRoutingService(
        BattleMessageParser battleMessageParser,
        BattleMessageService battleMessageService) {
        this.battleMessageParser = battleMessageParser;
        this.battleMessageService = battleMessageService;
    }

    /**
     * 处理创建战斗的特殊消息
     */
    public boolean routeCreateBattleMessage(ChannelHandlerContext ctx, int messageId, byte[] messageData) {
        Long userId = battleMessageParser.extractUserIdFromMessage(messageId, messageData, ctx);

        // userId 主要用于日志，可为空；不应阻塞战斗创建
        boolean success = battleMessageService.handleCreateBattle(ctx, userId, messageId, messageData);
        if (!success) {
            LOGGER.error("Failed to handle create battle request{}", userId != null ? (" for user: " + userId) : "");
        }

        return success;
    }

}
