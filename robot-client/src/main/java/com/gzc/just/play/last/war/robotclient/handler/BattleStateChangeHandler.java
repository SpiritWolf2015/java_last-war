package com.gzc.just.play.last.war.robotclient.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.robotclient.NettyRobotClient;

@MessageHandler(serverTypes = ServerType.ROBOT_CLIENT, peer = MessagePeer.GS)
public class BattleStateChangeHandler implements SimpleMessageHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(BattleStateChangeHandler.class);

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        GSToGC.BattleStateChange stateChange;
        if (message instanceof GSToGC.BattleStateChange) {
            stateChange = (GSToGC.BattleStateChange) message;
        } else if (message instanceof byte[]) {
            stateChange = GSToGC.BattleStateChange.parseFrom((byte[]) message);
        } else {
            LOGGER.warn("BattleStateChangeHandler received unsupported payload: {}",
                message == null ? "null" : message.getClass());
            return;
        }

        // 调试日志：打印收到的状态变化
        NettyRobotClient client = ctx.channel().attr(NettyRobotClient.CLIENT_KEY).get();
        Long battleId = (client != null) ? client.getBattleId() : null;
        Long robotId = (client != null) ? client.getRobotId() : null;
        LOGGER.debug("Robot {} received BattleStateChange: state={}, timeLeftSec={}, clientBattleId={}",
            robotId != null ? robotId : "unknown", stateChange.getState(), stateChange.getStatetimeleft(), battleId);

        if (client == null) {
            LOGGER.error("BattleStateChangeHandler unable to locate robot client for channel {}",
                ctx.channel().remoteAddress());
            return;
        }
        client.onBattleStateChanged(stateChange);
    }

    @Override
    public int getMessageId() {
        return 10;
    }

    @Override
    public String getName() {
        return "BattleStateChangeHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
