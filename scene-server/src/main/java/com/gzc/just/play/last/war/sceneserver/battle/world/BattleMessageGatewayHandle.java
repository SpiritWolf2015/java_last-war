package com.gzc.just.play.last.war.sceneserver.battle.world;

import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;

/**
 * 战斗消息入站能力早构造句柄。
 *
 * <p>早构造、不依赖战斗根对象；装配末尾由 BattleAssembler 经 bindMessageGateway 注入实际承载者，
 * 运行期把能力方法委托给该承载者，供单位对象图按能力域注入。
 */
@BattleScope
public class BattleMessageGatewayHandle implements BattleMessageGateway, InBattleService {
    @Inject
    public BattleMessageGatewayHandle() {
    }

    /** 装配末尾注入的本场消息入站承载者。 */
    private BattleMessageGateway messageGateway;

    /** 注入本场消息入站承载者；由 BattleAssembler 在承载者构造完成后调用。 */
    public void bindMessageGateway(BattleMessageGateway messageGateway) {
        this.messageGateway = messageGateway;
    }

    @Override
    public boolean submitMessage(long playerId, int messageId, byte[] messageBytes) {
        return messageGateway.submitMessage(playerId, messageId, messageBytes);
    }

    @Override
    public boolean submitMessage(long playerId, int messageId, byte[] messageBytes, ChannelHandlerContext ctx) {
        return messageGateway.submitMessage(playerId, messageId, messageBytes, ctx);
    }
}
