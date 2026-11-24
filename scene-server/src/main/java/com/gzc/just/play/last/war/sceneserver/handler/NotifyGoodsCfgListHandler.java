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
 * CS -> SS：NotifyGoodsCfgList
 * <p>
 * 对齐 C++：cfg[i] 为二进制 struct `SGoodsCfg`，当前仅解析 BuyItem/AskBuyGoods 所需的 CP 成本子集。
 */
@MessageHandler(serverTypes = ServerType.SCENE_SERVER, peer = MessagePeer.CS)
public class NotifyGoodsCfgListHandler implements SimpleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(NotifyGoodsCfgListHandler.class);

    UnitConfigManager unitConfigManager;

    SkillConfigManager skillConfigManager;

    /** 兼容历史测试：单测直接 new 本类后通过反射注入依赖。 */
    public NotifyGoodsCfgListHandler() {
    }

    /** 由显式装配入口构造注入，SHALL NOT 由 Dagger 图构造。 */
    public NotifyGoodsCfgListHandler(UnitConfigManager unitConfigManager, SkillConfigManager skillConfigManager) {
        this.unitConfigManager = unitConfigManager;
        this.skillConfigManager = skillConfigManager;
    }

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        CSToSS.NotifyGoodsCfgList msg;
        if (message instanceof byte[] bytes) {
            msg = CSToSS.NotifyGoodsCfgList.parseFrom(bytes);
        } else if (message instanceof CSToSS.NotifyGoodsCfgList m) {
            msg = m;
        } else {
            LOGGER.warn("Unexpected message type: {}", message != null ? message.getClass() : "null");
            return;
        }

        unitConfigManager.loadGoodsCfgList(msg);
        LOGGER.info("Load GoodsCfg: total={}", msg.getCfgCount());
    }

    @Override
    public int getMessageId() {
        return CSToSS.MsgId.eMsgToSSFromCS_NotifyGoodsCfgList_VALUE;
    }

    @Override
    public String getName() {
        return "NotifyGoodsCfgListHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
