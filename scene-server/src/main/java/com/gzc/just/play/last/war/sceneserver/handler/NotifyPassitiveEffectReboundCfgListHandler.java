package com.gzc.just.play.last.war.sceneserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;

/**
 * CS -> SS：NotifyPassitiveEffectReboundCfgList
 * <p>
 * 对齐 C++：cfg[i] 为二进制 struct `SSPassiveEffectCfg_Rebound`。
 */
@MessageHandler(serverTypes = ServerType.SCENE_SERVER, peer = MessagePeer.CS)
public class NotifyPassitiveEffectReboundCfgListHandler implements SimpleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(NotifyPassitiveEffectReboundCfgListHandler.class);

    SkillConfigManager skillConfigManager;

    PassiveSkillConfigManager passiveSkillConfigManager;

    /** 兼容历史测试：单测直接 new 本类后通过反射注入依赖。 */
    public NotifyPassitiveEffectReboundCfgListHandler() {
    }

    /** 由显式装配入口构造注入，SHALL NOT 由 Dagger 图构造。 */
    public NotifyPassitiveEffectReboundCfgListHandler(
        SkillConfigManager skillConfigManager,
        PassiveSkillConfigManager passiveSkillConfigManager) {
        this.skillConfigManager = skillConfigManager;
        this.passiveSkillConfigManager = passiveSkillConfigManager;
    }

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        CSToSS.NotifyPassitiveEffectReboundCfgList msg;
        if (message instanceof byte[] bytes) {
            msg = CSToSS.NotifyPassitiveEffectReboundCfgList.parseFrom(bytes);
        } else if (message instanceof CSToSS.NotifyPassitiveEffectReboundCfgList m) {
            msg = m;
        } else {
            LOGGER.warn("Unexpected message type: {}", message != null ? message.getClass() : "null");
            return;
        }

        passiveSkillConfigManager.loadPassitiveEffectReboundCfgList(msg);
    }

    @Override
    public int getMessageId() {
        return CSToSS.MsgId.eMsgToSSFromCS_NotifyPassitiveEffectReboundCfgList_VALUE;
    }

    @Override
    public String getName() {
        return "NotifyPassitiveEffectReboundCfgListHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
