package com.gzc.just.play.last.war.sceneserver.battle.processor;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleController;

/**
 * 战斗内入站消息处理器契约（controller 层）。
 *
 * <p>每个实现只负责一种 msgId 的 protobuf 反序列化与单行委托，不含业务分支。
 * 继承 {@link InBattleController} 使所有实现自动声明 controller 层次。
 */
public interface BattleMessageHandler extends InBattleController {

    /**
     * 处理一条已路由到本处理器的入站消息。
     *
     * @param playerId     玩家 guid
     * @param messageId    消息 ID
     * @param messageBytes protobuf 载荷
     * @param ctx          Netty 通道上下文，可为空
     * @throws Exception 解析或委托失败时抛出，由战斗 actor 统一记录
     */
    void handle(long playerId, int messageId, byte[] messageBytes, ChannelHandlerContext ctx) throws Exception;
}
