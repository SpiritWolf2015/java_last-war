package com.gzc.just.play.last.war.sceneserver.battle.processor.handler;

import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleEntryMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleController;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.system.EnterBattleResultService;

/** AskEnterBattle：进战结果回包 + 委托。 */
public final class AskEnterBattleMessageHandler implements BattleMessageHandler, InBattleController {

    private final EnterBattleResultService enterBattleResultService;

    private final BattleEntryMessageService service;

    private final BattleMessageOutbound outbound;

    @Inject
    public AskEnterBattleMessageHandler(BattleEntryMessageService service,
        BattleMessageOutbound outbound, EnterBattleResultService enterBattleResultService) {
        this.enterBattleResultService = enterBattleResultService;
        this.service = service;
        this.outbound = outbound;
    }

    @Override
    public void handle(long playerId, int messageId, byte[] messageBytes,
        ChannelHandlerContext ctx) throws Exception {
        GCToSS.AskEnterBattle msg = GCToSS.AskEnterBattle.parseFrom(messageBytes);
        var result = service.handleAskEnterBattle(playerId, msg.getBattleid(),
            "Player_" + playerId, playerId, msg.hasClientTime() ? msg.getClientTime() : null);
        if (!enterBattleResultService.isSuccess(result)) {
            outbound.sendAskRet(playerId,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_AskEnterBattle_VALUE, result.getErrorCode());
            return;
        }
        if (result.isReconnect()) {
            outbound.sendReconnectInfo(playerId, result.getReconnectInfo());
        }
        outbound.sendHeroList(playerId, result.getHeroList());
        outbound.sendBattleStateChange(playerId, result.getBattleStateChange());
    }
}
