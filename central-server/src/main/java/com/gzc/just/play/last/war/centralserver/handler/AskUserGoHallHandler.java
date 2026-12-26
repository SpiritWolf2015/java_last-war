package com.gzc.just.play.last.war.centralserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.global.DispatchCommandSink;
import com.gzc.just.play.last.war.centralserver.service.AskUserGoHallService;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

/**
 * 处理 Scene(SS) -> Central(CS) 的 AskUserGoHall (SSToCS, msgId=8226)。
 *
 * <p>对齐 C++ {@code CCSUserMgr::OnMsgFromSS_AskUserGoHall}
 * （{@code CentralServer/CSBattleMgr/CSUserMgr_SSMsg.cpp:65-91}）：按 {@code guid} 取用户后
 * 依次下发 finish / waiting 双状态。本类只做反序列化、guid 校验与命令投递，
 * 状态组包与下发 SHALL 全部在 {@link AskUserGoHallCommand} 内经全局 actor 完成（A1）。
 * 8226 发送侧在 C++ 第一方源码零命中，SHALL NOT 在本 change 补发送侧。</p>
 */
@MessageHandler(name = "AskUserGoHallHandler", serverTypes = ServerType.CENTRAL_SERVER,
    peer = MessagePeer.SS)
public class AskUserGoHallHandler implements SimpleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(AskUserGoHallHandler.class);

    private AskUserGoHallService askUserGoHallService;

    private DispatchCommandSink commandSink;

    /**
     * 由启动壳在图初始化后显式注入依赖。
     *
     * @param askUserGoHallService 回大厅状态下发服务
     * @param commandSink 把命令送入全局 actor 队列的窄回调
     */
    public void configure(AskUserGoHallService askUserGoHallService, DispatchCommandSink commandSink) {
        this.askUserGoHallService = askUserGoHallService;
        this.commandSink = commandSink;
    }

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        if (!(message instanceof SSToCS.AskUserGoHall msg)) {
            LOGGER.warn("Unexpected message type for AskUserGoHall: {}",
                message != null ? message.getClass() : "null");
            return;
        }
        if (!msg.hasGuid() || msg.getGuid() <= 0) {
            LOGGER.warn("AskUserGoHall got wrong guid={}", msg.hasGuid() ? msg.getGuid() : 0L);
            return;
        }
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：SS/GS/GC 入站连接虚拟线程 → 进程全局 actor
        commandSink.accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new AskUserGoHallCommand(askUserGoHallService, msg.getGuid()));
    }

    @Override
    public int getMessageId() {
        return SSToCS.MsgID.eMsgToCSFromSS_AskUserGoHall_VALUE;
    }

    @Override
    public String getName() {
        return "AskUserGoHallHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
