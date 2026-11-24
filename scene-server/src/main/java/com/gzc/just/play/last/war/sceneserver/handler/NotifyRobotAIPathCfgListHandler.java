package com.gzc.just.play.last.war.sceneserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager;

/**
 * CS -> SS：NotifyRobotAIPathCfgList
 * <p>
 * 对齐 C++：cfg[i] 为二进制 struct `SRobotAIPathCfg`，用于 MoveByPath 等节点的路径点。
 */
@MessageHandler(serverTypes = ServerType.SCENE_SERVER, peer = MessagePeer.CS)
public class NotifyRobotAIPathCfgListHandler implements SimpleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(NotifyRobotAIPathCfgListHandler.class);

    SkillConfigManager skillConfigManager;

    RobotAiConfigManager robotAiConfigManager;

    /** 兼容历史测试：单测直接 new 本类后通过反射注入依赖。 */
    public NotifyRobotAIPathCfgListHandler() {
    }

    /** 由显式装配入口构造注入，SHALL NOT 由 Dagger 图构造。 */
    public NotifyRobotAIPathCfgListHandler(
        SkillConfigManager skillConfigManager,
        RobotAiConfigManager robotAiConfigManager) {
        this.skillConfigManager = skillConfigManager;
        this.robotAiConfigManager = robotAiConfigManager;
    }

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        CSToSS.NotifyRobotAIPathCfgList msg;
        if (message instanceof byte[] bytes) {
            msg = CSToSS.NotifyRobotAIPathCfgList.parseFrom(bytes);
        } else if (message instanceof CSToSS.NotifyRobotAIPathCfgList m) {
            msg = m;
        } else {
            LOGGER.warn("Unexpected message type: {}", message != null ? message.getClass() : "null");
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
        return LOGGER;
    }
}
