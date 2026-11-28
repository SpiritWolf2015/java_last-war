package com.gzc.just.play.last.war.sceneserver.battle.processor.handler;

import javax.inject.Inject;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleController;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattlePlayerStateMessageService;

/**
 * 引导战专属的 AskGuideStepComp 覆盖处理器。
 *
 * <p>当前仅作「按 battleType 差异化 handler 集合」机制的可观测覆盖：仍委托同一战斗级
 * service，保持业务语义不变；引导战专属的业务差异由后续 change 在此处填充。
 */
public final class GuideStepCompGuideMessageHandler implements BattleMessageHandler, InBattleController {

    private static final Logger LOGGER = LoggerFactory.getLogger(GuideStepCompGuideMessageHandler.class);

    private final BattlePlayerStateMessageService service;

    @Inject
    public GuideStepCompGuideMessageHandler(BattlePlayerStateMessageService service) {
        this.service = service;
    }

    @Override
    public void handle(long playerId, int messageId, byte[] messageBytes,
        ChannelHandlerContext ctx) throws Exception {
        LOGGER.debug("[GUIDE_MSG] guide step comp from player={}", playerId);
        service.handleGuideStepComp(playerId, GCToSS.AskSSGuideStepComp.parseFrom(messageBytes));
    }
}
