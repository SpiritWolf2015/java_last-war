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
 * CS -> SS：NotifySkillModelAccountCfgCfgList
 * <p>
 * 对齐 C++：cfg[i] 为二进制 struct `SSkillModelAccountCfg`，用于结算模块(Account/Caculate)加载。
 */
@MessageHandler(serverTypes = ServerType.SCENE_SERVER, peer = MessagePeer.CS)
public class NotifySkillModelAccountCfgCfgListHandler implements SimpleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(NotifySkillModelAccountCfgCfgListHandler.class);

    SkillConfigManager skillConfigManager;

    /** 兼容历史测试：单测直接 new 本类后通过反射注入依赖。 */
    public NotifySkillModelAccountCfgCfgListHandler() {
    }

    /** 由显式装配入口构造注入，SHALL NOT 由 Dagger 图构造。 */
    public NotifySkillModelAccountCfgCfgListHandler(SkillConfigManager skillConfigManager) {
        this.skillConfigManager = skillConfigManager;
    }

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        CSToSS.NotifySkillModelAccountCfgCfgList msg;
        if (message instanceof byte[] bytes) {
            msg = CSToSS.NotifySkillModelAccountCfgCfgList.parseFrom(bytes);
        } else if (message instanceof CSToSS.NotifySkillModelAccountCfgCfgList m) {
            msg = m;
        } else {
            LOGGER.warn("Unexpected message type: {}", message != null ? message.getClass() : "null");
            return;
        }

        skillConfigManager.loadSkillModelAccountCfgList(msg);
    }

    @Override
    public int getMessageId() {
        return CSToSS.MsgId.eMsgToSSFromCS_NotifySkillModelAccountCfgCfgList_VALUE;
    }

    @Override
    public String getName() {
        return "NotifySkillModelAccountCfgCfgListHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
