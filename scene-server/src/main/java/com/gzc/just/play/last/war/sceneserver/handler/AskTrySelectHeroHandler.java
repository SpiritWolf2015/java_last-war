package com.gzc.just.play.last.war.sceneserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.handler.VirtualThreadNettyServer;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;

@Component
@MessageHandler(serverTypes = {MessageHandler.ServerType.SCENE_SERVER}, peer = MessageHandler.MessagePeer.GC)
public class AskTrySelectHeroHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(AskTrySelectHeroHandler.class);

    @Autowired
    private EnhancedBattleSessionManager enhancedBattleSessionManager;

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        if (!(message instanceof GCToSS.TrySeleceHero)) {
            LOGGER.warn("AskTrySelectHeroHandler received unexpected message type: {}",
                    message != null ? message.getClass() : "null");
            return;
        }

        GCToSS.TrySeleceHero req = (GCToSS.TrySeleceHero) message;

        Long userId = ctx.channel().attr(VirtualThreadNettyServer.ServerAttributes.USER_ID).get();
        if (userId == null) {
            Integer gcNetId = NetUtils.resolveGcNetId(ctx);
            if (gcNetId == null) {
                LOGGER.warn("UserId/gcNetId not found in channel context");
                return;
            }
            userId = gcNetId.longValue();
        }

        // 强 A 形态：网络线程只做解析与投递，真正写战斗状态在 battle 线程执行。
        boolean submitted = enhancedBattleSessionManager.submitPlayerMessageByUser(
                userId,
                GCToSS.MsgNum.eMsgToGSToSSFromGC_AskTrySelectHero_VALUE,
                req.toByteArray(),
                ctx
        );

        if (!submitted) {
            LOGGER.warn("TrySelectHero submit failed: userId={} heroId={}", userId, req.getHeroid());
        }
    }

    @Override
    public int getMessageId() {
        return GCToSS.MsgNum.eMsgToGSToSSFromGC_AskTrySelectHero_VALUE;
    }

    @Override
    public String getName() {
        return "AskTrySelectHeroHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
