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

/**
 * CS -> SS：NotifySkillModelLinkCfgList
 * <p>
 * 对齐 C++：cfg[i] 为二进制 struct `SSkillModelLinkCfg`，用于连线模块加载。
 */
@MessageHandler(serverTypes = ServerType.SCENE_SERVER, peer = MessagePeer.CS)
public class NotifySkillModelLinkCfgListHandler implements SimpleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(NotifySkillModelLinkCfgListHandler.class);

    SkillConfigManager skillConfigManager;

    /** 兼容历史测试：单测直接 new 本类后通过反射注入依赖。 */
    public NotifySkillModelLinkCfgListHandler() {
    }

    /** 由显式装配入口构造注入，SHALL NOT 由 Dagger 图构造。 */
    public NotifySkillModelLinkCfgListHandler(SkillConfigManager skillConfigManager) {
        this.skillConfigManager = skillConfigManager;
    }

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        CSToSS.NotifySkillModelLinkCfgList msg;
        if (message instanceof byte[] bytes) {
            msg = CSToSS.NotifySkillModelLinkCfgList.parseFrom(bytes);
        } else if (message instanceof CSToSS.NotifySkillModelLinkCfgList m) {
            msg = m;
        } else {
            LOGGER.warn("Unexpected message type: {}", message != null ? message.getClass() : "null");
            return;
        }

        skillConfigManager.loadSkillModelLinkCfgList(msg);
    }

    @Override
    public int getMessageId() {
        return CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelLinkCfgList_VALUE;
    }

    @Override
    public String getName() {
        return "NotifySkillModelLinkCfgListHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
