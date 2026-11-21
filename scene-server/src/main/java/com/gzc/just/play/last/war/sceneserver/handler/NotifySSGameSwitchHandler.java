package com.gzc.just.play.last.war.sceneserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;

/**
 * 服务器功能开关下发（CSToSS.SSGameFuncSwitch 16426）。
 *
 * 与 C++ 一致：这是结构化消息（逐字段 set），不走 struct memcpy。
 */
@MessageHandler(name = "NotifySSGameSwitchHandler", serverTypes = ServerType.SCENE_SERVER,
    peer = MessagePeer.CS)
public class NotifySSGameSwitchHandler implements SimpleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(NotifySSGameSwitchHandler.class);

    /** 日志开关：由 CS 连接线程在 handle 中写入，当前无跨线程读点（按线程归属规范不加可见性修饰）。 */
    private int logSwitch;

    /** GM 开关：同 logSwitch，由 CS 连接线程写入。 */
    private int gmSwitch;

    /** 小兵开关：同 logSwitch，由 CS 连接线程写入。 */
    private int solderSwitch;

    /** 野怪开关：同 logSwitch，由 CS 连接线程写入。 */
    private int monsterSwitch;

    /** 祭坛小兵开关：同 logSwitch，由 CS 连接线程写入。 */
    private int altarSolderSwitch;

    /** 日志刷新周期：同 logSwitch，由 CS 连接线程写入。 */
    private int logRefreshTime;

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
