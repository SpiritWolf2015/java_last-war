package com.gzc.just.play.last.war.sceneserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;

/**
 * CS -> SS：NotifyRobotAICfgList
 * <p>
 * 对齐 C++：cfg[i] 为二进制 struct `SRobotAICfg`，用于配置驱动机器人行为树。
 */
@MessageHandler(serverTypes = ServerType.SCENE_SERVER, peer = MessagePeer.CS)
public class NotifyRobotAICfgListHandler implements SimpleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(NotifyRobotAICfgListHandler.class);

    @Autowired
    private SkillConfigManager skillConfigManager;

    @Autowired
    private RobotAiConfigManager robotAiConfigManager;

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        CSToSS.NotifyRobotAICfgList msg;
        if (message instanceof byte[] bytes) {
            msg = CSToSS.NotifyRobotAICfgList.parseFrom(bytes);
        } else if (message instanceof CSToSS.NotifyRobotAICfgList m) {
            msg = m;
        } else {
            LOGGER.warn("Unexpected message type: {}", message != null ? message.getClass() : "null");
            return;
        }

        robotAiConfigManager.loadRobotAICfgList(msg);
    }

    @Override
    public int getMessageId() {
        return CSToSS.MsgId.eMsgToSSFromCS_NotifyRobotAICfgList_VALUE;
    }

    @Override
    public String getName() {
        return "NotifyRobotAICfgListHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
