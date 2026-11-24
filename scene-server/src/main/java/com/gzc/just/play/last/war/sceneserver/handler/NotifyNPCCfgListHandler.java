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
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;

/**
 * CS -> SS：NotifyNPCCfgList
 * <p>
 * 对齐 C++：cfg[i] 为二进制 struct `SNPCCfg`，用于 NPC 体型/碰撞参数（collideRadius + eNPCCate）。
 */
@MessageHandler(serverTypes = ServerType.SCENE_SERVER, peer = MessagePeer.CS)
public class NotifyNPCCfgListHandler implements SimpleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(NotifyNPCCfgListHandler.class);

    UnitConfigManager unitConfigManager;

    SkillConfigManager skillConfigManager;

    /** 兼容历史测试：单测直接 new 本类后通过反射注入依赖。 */
    public NotifyNPCCfgListHandler() {
    }

    /** 由显式装配入口构造注入，SHALL NOT 由 Dagger 图构造。 */
    public NotifyNPCCfgListHandler(UnitConfigManager unitConfigManager, SkillConfigManager skillConfigManager) {
        this.unitConfigManager = unitConfigManager;
        this.skillConfigManager = skillConfigManager;
    }

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        CSToSS.NotifyNPCCfgList msg;
        if (message instanceof byte[] bytes) {
            msg = CSToSS.NotifyNPCCfgList.parseFrom(bytes);
        } else if (message instanceof CSToSS.NotifyNPCCfgList m) {
            msg = m;
        } else {
            LOGGER.warn("Unexpected message type: {}", message != null ? message.getClass() : "null");
            return;
        }

        unitConfigManager.loadNpcCfgList(msg);
        LOGGER.info("Load NPCCfg: total={}", msg.getCfgCount());
    }

    @Override
    public int getMessageId() {
        return CSToSS.MsgId.eMsgToSSFromCS_NotifyNPCCfgList_VALUE;
    }

    @Override
    public String getName() {
        return "NotifyNPCCfgListHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
