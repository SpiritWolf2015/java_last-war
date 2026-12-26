package com.gzc.just.play.last.war.centralserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.global.DispatchCommandSink;
import com.gzc.just.play.last.war.centralserver.user.guide.GuideStepDao;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

/**
 * 处理 Scene(SS) -> Central(CS) 的 UpGuideBattleStep (SSToCS, msgId=8231)。
 *
 * <p>对齐 C++ {@code CCSUserMgr::OnMsgFromSS_AskUpdateBattleTaskSetps}
 * （{@code CentralServer/CSBattleMgr/CSUserMgr_SSMsg.cpp:93-111}）：按 {@code guid}
 * 取用户后 {@code DBPoster_UpdateUser(pcUser)}。本类只做反序列化、身份解析与命令投递，
 * 进度写回由 {@link UpGuideBattleStepCommand} 在全局 actor 线程内完成；
 * C++ handler 未读取的 {@code taskid} / {@code num} SHALL NOT 自造语义。</p>
 */
@MessageHandler(name = "UpGuideBattleStepHandler", serverTypes = ServerType.CENTRAL_SERVER,
    peer = MessagePeer.SS)
public class UpGuideBattleStepHandler implements SimpleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(UpGuideBattleStepHandler.class);

    private GuideStepDao guideStepDao;

    private DispatchCommandSink commandSink;

    /**
     * 由启动壳在图初始化后显式注入依赖。
     *
     * @param guideStepDao 教学进度仓储
     * @param commandSink 把命令送入全局 actor 队列的窄回调
     */
    public void configure(GuideStepDao guideStepDao, DispatchCommandSink commandSink) {
        this.guideStepDao = guideStepDao;
        this.commandSink = commandSink;
    }

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        if (!(message instanceof SSToCS.UpGuideBattleStep msg)) {
            LOGGER.warn("Unexpected message type for UpGuideBattleStep: {}",
                message != null ? message.getClass() : "null");
            return;
        }
        if (!msg.hasGuid() || msg.getGuid() <= 0) {
            LOGGER.warn("UpGuideBattleStep got wrong guid={}", msg.hasGuid() ? msg.getGuid() : 0L);
            return;
        }
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：SS/GS/GC 入站连接虚拟线程 → 进程全局 actor
        commandSink.accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new UpGuideBattleStepCommand(guideStepDao, msg.getGuid()));
    }

    @Override
    public int getMessageId() {
        return SSToCS.MsgID.eMsgToCSFromSS_UpdateGuideBattleStep_VALUE;
    }

    @Override
    public String getName() {
        return "UpGuideBattleStepHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
