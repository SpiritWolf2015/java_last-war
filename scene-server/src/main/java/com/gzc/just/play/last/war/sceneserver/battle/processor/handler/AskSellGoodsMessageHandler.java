package com.gzc.just.play.last.war.sceneserver.battle.processor.handler;

import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleController;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;

/** AskSellGoods：解析槽位并委托。 */
public final class AskSellGoodsMessageHandler implements BattleMessageHandler, InBattleController {

    private final BattleGoodsMessageService service;

    @Inject
    public AskSellGoodsMessageHandler(BattleGoodsMessageService service) {
        this.service = service;
    }

    @Override
    public void handle(long playerId, int messageId, byte[] messageBytes,
        ChannelHandlerContext ctx) throws Exception {
        service.handleSellGoods(playerId, GCToSS.SellGoods.parseFrom(messageBytes).getGoodspos());
    }
}
