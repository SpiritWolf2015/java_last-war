package com.gzc.just.play.last.war.sceneserver.handler;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.common.handler.VirtualThreadNettyServer;
import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
@MessageHandler(serverTypes = {MessageHandler.ServerType.SCENE_SERVER})
public class AskTrySelectHeroHandler implements SimpleMessageHandler {
    private static final Logger log = LoggerFactory.getLogger(AskTrySelectHeroHandler.class);

    @Autowired
    private BattleService battleService;

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        if (!(message instanceof GCToSS.TrySeleceHero)) {
            log.warn("AskTrySelectHeroHandler received unexpected message type: {}", 
                    message != null ? message.getClass() : "null");
            return;
        }
        
        GCToSS.TrySeleceHero req = (GCToSS.TrySeleceHero) message;
        
        Long userId = ctx.channel().attr(VirtualThreadNettyServer.ServerAttributes.USER_ID).get();
        if (userId == null) {
            Integer gcNetId = NetUtils.resolveGcNetId(ctx);
            if (gcNetId == null) {
                log.warn("UserId/gcNetId not found in channel context");
                return;
            }
            userId = gcNetId.longValue();
        }

        log.info("Robot {} trying to select hero: {}", userId, req.getHeroid());
        boolean success = battleService.trySelectHero(userId, req.getHeroid());
        if (success) {
            log.info("Robot {} successfully tried to select hero: {}", userId, req.getHeroid());
        } else {
            log.warn("Robot {} failed to try select hero: {}", userId, req.getHeroid());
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
        return log;
    }
}
