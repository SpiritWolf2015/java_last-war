package com.gzc.just.play.last.war.sceneserver.handler;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConfigManager;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * CS -> SS: NotifyRobotAIPathCfgList
 * <p>
 * 对齐 C++：cfg[i] 为二进制 struct `SRobotAIPathCfg`，用于 MoveByPath 等节点的路径点。
 */
@Component
@MessageHandler(serverTypes = MessageHandler.ServerType.SCENE_SERVER, peer = MessageHandler.MessagePeer.CS)
public class NotifyRobotAIPathCfgListHandler implements SimpleMessageHandler {

    private static final Logger log = LoggerFactory.getLogger(NotifyRobotAIPathCfgListHandler.class);

    @Autowired
    private SkillConfigManager skillConfigManager;

    @Autowired
    private RobotAiConfigManager robotAiConfigManager;

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        CSToSS.NotifyRobotAIPathCfgList msg;
        if (message instanceof byte[] bytes) {
            msg = CSToSS.NotifyRobotAIPathCfgList.parseFrom(bytes);
        } else if (message instanceof CSToSS.NotifyRobotAIPathCfgList m) {
            msg = m;
        } else {
            log.warn("Unexpected message type: {}", message != null ? message.getClass() : "null");
            return;
        }

        robotAiConfigManager.loadRobotAIPathCfgList(msg);
    }

    @Override
    public int getMessageId() {
        return CSToSS.MsgId.eMsgToSSFromCS_NotifyRobotAIPathCfgList_VALUE;
    }

    @Override
    public String getName() {
        return "NotifyRobotAIPathCfgListHandler";
    }

    @Override
    public Logger getLogger() {
        return log;
    }
}
