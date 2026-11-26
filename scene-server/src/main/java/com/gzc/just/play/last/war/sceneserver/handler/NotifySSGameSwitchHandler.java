package com.gzc.just.play.last.war.sceneserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.config.SceneFunctionSwitchManager;

/**
 * 服务器功能开关下发（CSToSS.SSGameFuncSwitch 16426）。
 *
 * <p>只做反序列化与单行委托：开关状态由 {@link SceneFunctionSwitchManager} 唯一持有，
 * SHALL NOT 在 handler 实例上自持一份。与 C++ 一致，这是结构化消息，不走 memcpy。</p>
 */
@MessageHandler(name = "NotifySSGameSwitchHandler", serverTypes = ServerType.SCENE_SERVER,
    peer = MessagePeer.CS)
public class NotifySSGameSwitchHandler implements SimpleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(NotifySSGameSwitchHandler.class);

    private final SceneFunctionSwitchManager functionSwitch;

    /** 构造开关下发处理器。 */
    public NotifySSGameSwitchHandler(SceneFunctionSwitchManager functionSwitch) {
        this.functionSwitch = functionSwitch;
    }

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
        if (functionSwitch == null) {
            LOGGER.warn("[SSGameSwitch] function switch manager is null, ignore msgId={}", msg.getMsgid());
            return;
        }
        functionSwitch.update(msg);
        LOGGER.info("[SSGameSwitch] updated: log={} gm={} solder={} monster={} altar={} refreshTime={}",
            msg.getLogWitch(), msg.getGmWitch(), msg.getSolderwitch(),
            msg.getMonsterwitch(), msg.getAltarsolderwitch(), msg.getLogrefshtime());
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
