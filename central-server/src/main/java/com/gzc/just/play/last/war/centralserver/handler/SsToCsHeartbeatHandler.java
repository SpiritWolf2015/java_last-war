package com.gzc.just.play.last.war.centralserver.handler;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.connection.SceneServerIdentity;
import com.gzc.just.play.last.war.centralserver.connection.SceneServerRegistry;
import com.gzc.just.play.last.war.centralserver.global.DispatchCommandSink;
import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.annotation.ServerType;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.heartbeat.HeartbeatTime;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

/**
 * SS -> CS 心跳：收到 {@code SSToCS.AskPing}(8193) 后回 {@code CSToSS.PingRet}(16385)。
 *
 * 移植 C++：SceneServer `CSSWorkThreadMgr::CheckCSConnect()`
 * （`cpp_lastwar/SceneServer/SSBattleMgr/SSWorkThreadMgr.cpp:249-253`）发请求，
 * CentralServer `CCSKernel::OnMsgFromSS_AskPing()`
 * （`CentralServer/CSBattleMgr/CSKernel_MainThread.cpp:115-123`）回 `CSToSS::PingRet`。
 *
 * 与 {@link GsToCsHeartbeatHandler} 同为 8193，靠 peer=SS / peer=GS 分表共存
 * （C++ 里对应 OnMsgFromGS_AskPing 与 OnMsgFromSS_AskPing 两个函数）。
 */
@MessageHandler(
    name = "SsToCsHeartbeatHandler",
    serverTypes = {ServerType.CENTRAL_SERVER},
    peer = MessagePeer.SS)
public class SsToCsHeartbeatHandler implements SimpleMessageHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(SsToCsHeartbeatHandler.class);

    private static final int REQUEST_ID = SSToCS.MsgID.eMsgToCSFromSS_AskPing_VALUE;       // 8193

    private static final int RESPONSE_ID = CSToSS.MsgId.eMsgToSSFromCS_AskPingRet_VALUE;   // 16385

    private SceneServerRegistry sceneServerRegistry;

    private DispatchCommandSink commandSink;

    /**
     * 由启动壳显式注入 SS 实例注册表。
     *
     * @param sceneServerRegistry SceneServer 实例注册表
     */
    public void configure(SceneServerRegistry sceneServerRegistry) {
        this.sceneServerRegistry = sceneServerRegistry;
    }

    /**
     * 由启动壳在图初始化后注入全局 actor 命令通道。
     *
     * @param commandSink 把具名命令送入全局 actor 命令队列的回调
     */
    public void configureCommandSink(DispatchCommandSink commandSink) {
        this.commandSink = commandSink;
    }

    @Override
    public void handle(Object message, ChannelHandlerContext ctx) throws Exception {
        long remoteTime = HeartbeatTime.extract(message, SSToCS.AskPing.getDefaultInstance());
        LOGGER.debug("Received SS heartbeat ping from {} (remoteTime={})", ctx.channel().remoteAddress(), remoteTime);

        CSToSS.PingRet pong = CSToSS.PingRet.newBuilder()
            .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_AskPingRet)
            .setTime(remoteTime)
            .build();

        // 对齐 C++ OnMsgFromSS_AskPing（CSKernel_MainThread.cpp:156）：回包前 piSSInfo->ResetPing()
        // 刷新该 SS 实例的 ping 新鲜时间，供建战选路过滤假死实例
        Integer ssid = SceneServerIdentity.readSsid(ctx.channel());
        if (ssid != null) {
            // 注册表运行态只由中心服全局 actor 线程读写，连接线程经具名命令投递
            // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：SS/GS/GC 入站连接虚拟线程 → 进程全局 actor
            commandSink.accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
                new SceneServerPingCommand(sceneServerRegistry, ssid));
        }

        NetUtils.sendMsg(ctx.channel(), RESPONSE_ID, pong);
    }

    @Override
    public int getMessageId() {
        return REQUEST_ID;
    }

    @Override
    public String getName() {
        return "SsToCsHeartbeatHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
