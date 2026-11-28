package com.gzc.just.play.last.war.sceneserver.battle.processor.handler;

import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleController;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;

/** AskMoveGoods：解析起止槽位并委托。 */
public final class AskMoveGoodsMessageHandler implements BattleMessageHandler, InBattleController {

    private final BattleGoodsMessageService service;

    @Inject
    public AskMoveGoodsMessageHandler(BattleGoodsMessageService service) {
        this.service = service;
    }

    @Override
    public void handle(long playerId, int messageId, byte[] messageBytes,
        ChannelHandlerContext ctx) throws Exception {
        GCToSS.MoveGoods msg = GCToSS.MoveGoods.parseFrom(messageBytes);
        service.handleMoveGoods(playerId, msg.getFrompos(), msg.getTopos());
    }
}
