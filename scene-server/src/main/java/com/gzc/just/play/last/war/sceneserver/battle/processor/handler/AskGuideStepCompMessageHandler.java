package com.gzc.just.play.last.war.sceneserver.battle.processor.handler;

import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleController;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattlePlayerStateMessageService;

/** AskGuideStepComp：透传引导步骤消息。 */
public final class AskGuideStepCompMessageHandler implements BattleMessageHandler, InBattleController {

    private final BattlePlayerStateMessageService service;

    @Inject
    public AskGuideStepCompMessageHandler(BattlePlayerStateMessageService service) {
        this.service = service;
    }

    @Override
    public void handle(long playerId, int messageId, byte[] messageBytes,
        ChannelHandlerContext ctx) throws Exception {
        service.handleGuideStepComp(playerId, GCToSS.AskSSGuideStepComp.parseFrom(messageBytes));
    }
}
