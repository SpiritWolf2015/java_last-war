package com.gzc.just.play.last.war.sceneserver.handler;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * CS -> SS: NotifyPassitiveEffectBloodSeekCfgList
 * <p>
 * 对齐 C++：cfg[i] 为二进制 struct `SSPassiveEffectCfg_BloodSeek`。
 */
@Component
@MessageHandler(serverTypes = MessageHandler.ServerType.SCENE_SERVER, peer = MessageHandler.MessagePeer.CS)
public class NotifyPassitiveEffectBloodSeekCfgListHandler implements SimpleMessageHandler {

    private static final Logger log = LoggerFactory.getLogger(NotifyPassitiveEffectBloodSeekCfgListHandler.class);

    @Autowired
    private SkillConfigManager skillConfigManager;

    @Autowired
    private PassiveSkillConfigManager passiveSkillConfigManager;

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        CSToSS.NotifyPassitiveEffectBloodSeekCfgList msg;
        if (message instanceof byte[] bytes) {
            msg = CSToSS.NotifyPassitiveEffectBloodSeekCfgList.parseFrom(bytes);
        } else if (message instanceof CSToSS.NotifyPassitiveEffectBloodSeekCfgList m) {
            msg = m;
        } else {
            log.warn("Unexpected message type: {}", message != null ? message.getClass() : "null");
            return;
        }

        passiveSkillConfigManager.loadPassitiveEffectBloodSeekCfgList(msg);
    }

    @Override
    public int getMessageId() {
        return CSToSS.MsgId.eMsgToSSFromCS_NotifyPassitiveEffectBloodSeekCfgList_VALUE;
    }

    @Override
    public String getName() {
        return "NotifyPassitiveEffectBloodSeekCfgListHandler";
    }

    @Override
    public Logger getLogger() {
        return log;
    }
}
