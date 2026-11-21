package com.gzc.just.play.last.war.sceneserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.config.ShopConfigManager;

/**
 * 商店配置下发（CSToSS.NotifyShopCfgList 16395）。
 *
 * 移植 C++ SSCfgMgr::OnMsgFromCS_NotifyShopCfgList → AddShopCfg。
 */
@MessageHandler(name = "NotifyShopCfgListHandler", serverTypes = ServerType.SCENE_SERVER,
    peer = MessagePeer.CS)
public class NotifyShopCfgListHandler implements SimpleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(NotifyShopCfgListHandler.class);

    private final ShopConfigManager shopConfigManager;

    public NotifyShopCfgListHandler(ShopConfigManager shopConfigManager) {
        this.shopConfigManager = shopConfigManager;
    }

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        if (message instanceof CSToSS.NotifyShopCfgList msg) {
            shopConfigManager.loadShopCfgList(msg);
        } else if (message instanceof byte[] bytes) {
            shopConfigManager.loadShopCfgList(CSToSS.NotifyShopCfgList.parseFrom(bytes));
        } else {
            LOGGER.error("NotifyShopCfgListHandler received unsupported payload: {}",
                message == null ? "null" : message.getClass().getName());
        }
    }

    @Override
    public int getMessageId() {
        return CSToSS.MsgId.eMsgToSSFromCS_NotifyShopCfgList_VALUE;
    }

    @Override
    public String getName() {
        return "NotifyShopCfgListHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
