package com.gzc.just.play.last.war.sceneserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;

/**
 * 服务器功能开关下发（CSToSS.SSGameFuncSwitch 16426）。
 *
 * 与 C++ 一致：这是结构化消息（逐字段 set），不走 struct memcpy。
 */
@Component
@MessageHandler(name = "NotifySSGameSwitchHandler", serverTypes = MessageHandler.ServerType.SCENE_SERVER,
        peer = MessageHandler.MessagePeer.CS)
public class NotifySSGameSwitchHandler implements SimpleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(NotifySSGameSwitchHandler.class);

    private volatile int logSwitch;
    private volatile int gmSwitch;
    private volatile int solderSwitch;
    private volatile int monsterSwitch;
    private volatile int altarSolderSwitch;
    private volatile int logRefreshTime;

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        CSToSS.SSGameFuncSwitch msg;
        if (message instanceof CSToSS.SSGameFuncSwitch value) {
            msg = value;
        } else if (message instanceof byte[] bytes) {
            msg = CSToSS.SSGameFuncSwitch.parseFrom(bytes);
        } else {
            LOGGER.error("NotifySSGameSwitchHandler received unsupported payload: {}",
                    message == null ? "null" : message.getClass().getName());
            return;
        }
        logSwitch = msg.getLogWitch();
        gmSwitch = msg.getGmWitch();
        solderSwitch = msg.getSolderwitch();
        monsterSwitch = msg.getMonsterwitch();
        altarSolderSwitch = msg.getAltarsolderwitch();
        logRefreshTime = msg.getLogrefshtime();
        LOGGER.info("[SSGameSwitch] log={} gm={} solder={} monster={} altarSolder={} refreshTime={}",
                logSwitch, gmSwitch, solderSwitch, monsterSwitch, altarSolderSwitch, logRefreshTime);
    }

    public int getLogSwitch() {
        return logSwitch;
    }

    public int getGmSwitch() {
        return gmSwitch;
    }

    @Override
    public int getMessageId() {
        return CSToSS.MsgId.eMsgToSSFromCS_NotifySSGameSwitch_VALUE;
    }

    @Override
    public String getName() {
        return "NotifySSGameSwitchHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
