package com.gzc.just.play.last.war.centralserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.battle.BattleManager;
import com.gzc.just.play.last.war.centralserver.global.DispatchCommandSink;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

/**
 * 处理 Scene(SS) -> Central(CS) 的 FinishBattle (SSToCS, msgId=8310)。
 *
 * <p>本类只做反序列化与命令投递：结算写入与下行响应 SHALL 由
 * {@link FinishBattleCommand} 在全局 actor 线程内完成，消除连接虚拟线程对
 * {@link BattleManager} 的越界写入。
 */
@MessageHandler(name = "FinishBattleHandler", serverTypes = ServerType.CENTRAL_SERVER,
    peer = MessagePeer.SS)
public class FinishBattleHandler implements SimpleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(FinishBattleHandler.class);

    private BattleManager battleManager;

    private DispatchCommandSink commandSink;

    /**
     * 由启动壳在图初始化后显式注入依赖。
     *
     * @param battleManager 进程级战斗状态中心
     * @param commandSink 把命令送入全局 actor 队列的窄回调
     */
    public void configure(BattleManager battleManager, DispatchCommandSink commandSink) {
        this.battleManager = battleManager;
        this.commandSink = commandSink;
    }

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        SSToCS.FinishBattle finishBattle;
        if (message instanceof byte[] bytes) {
            finishBattle = SSToCS.FinishBattle.parseFrom(bytes);
        } else if (message instanceof SSToCS.FinishBattle msg) {
            finishBattle = msg;
        } else {
            LOGGER.warn("Unexpected message type for FinishBattle: {}", message != null ? message.getClass() : "null");
            return;
        }

        // 写入与响应 SHALL 在 owner 线程内完成，保持协议时序
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：SS/GS/GC 入站连接虚拟线程 → 进程全局 actor
        commandSink.accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new FinishBattleCommand(battleManager, finishBattle, ctx));
    }

    @Override
    public int getMessageId() {
        return SSToCS.MsgID.eMsgToCSFromSS_FinishBattle_VALUE;
    }

    @Override
    public String getName() {
        return "FinishBattleHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
