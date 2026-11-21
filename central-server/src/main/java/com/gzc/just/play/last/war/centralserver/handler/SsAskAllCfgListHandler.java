package com.gzc.just.play.last.war.centralserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.config.cs.CsCfgFanoutService;
import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

/**
 * SceneServer 请求全量配置（SSToCS.AskAllCfgList 8199）。
 *
 * 移植 C++ CCSBattleMgr::OnMsgFromSS_AskAllCfgList（CSBattleMgr_SSMsg.cpp:93-118）：
 * 按原件的顺序向该 SS 下发全部配置表。
 */
@MessageHandler(name = "SsAskAllCfgListHandler", serverTypes = ServerType.CENTRAL_SERVER,
    peer = MessagePeer.SS)
public class SsAskAllCfgListHandler implements SimpleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(SsAskAllCfgListHandler.class);

    private static final int MSG_ID = SSToCS.MsgID.eMsgToCSFromSS_AskAllCfgList_VALUE;

    private final CsCfgFanoutService fanoutService;

    public SsAskAllCfgListHandler(CsCfgFanoutService fanoutService) {
        this.fanoutService = fanoutService;
    }

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        LOGGER.info("[SsAskAllCfgList] scene server requested all cfg, start fanout");
        fanoutService.fanoutAll(ctx);
    }

    @Override
    public int getMessageId() {
        return MSG_ID;
    }

    @Override
    public String getName() {
        return "SsAskAllCfgListHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
