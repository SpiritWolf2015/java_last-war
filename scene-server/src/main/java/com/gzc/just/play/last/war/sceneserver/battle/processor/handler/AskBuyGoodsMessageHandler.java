package com.gzc.just.play.last.war.sceneserver.battle.processor.handler;

import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleController;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;

/** AskBuyGoods：解析 typeid 并委托。 */
public final class AskBuyGoodsMessageHandler implements BattleMessageHandler, InBattleController {

    private final BattleGoodsMessageService service;

    @Inject
    public AskBuyGoodsMessageHandler(BattleGoodsMessageService service) {
        this.service = service;
    }

    @Override
    public void handle(long playerId, int messageId, byte[] messageBytes,
        ChannelHandlerContext ctx) throws Exception {
        service.handleBuyGoods(playerId, GCToSS.BuyGoods.parseFrom(messageBytes).getTypeid());
    }
}
