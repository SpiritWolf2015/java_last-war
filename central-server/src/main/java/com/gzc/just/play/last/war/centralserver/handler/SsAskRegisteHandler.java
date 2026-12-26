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
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

/**
 * SceneServer 注册请求（SSToCS.AskRegiste 8194）。
 *
 * 移植 C++ Net/SceneSession.cpp:79 的 Msg_Handle_Init：登记 SS 的监听地址并回
 * CSToSS.AskRegisteRet(16386)。
 */
@MessageHandler(name = "SsAskRegisteHandler", serverTypes = ServerType.CENTRAL_SERVER,
    peer = MessagePeer.SS)
public class SsAskRegisteHandler implements SimpleMessageHandler {

    private SceneServerRegistry sceneServerRegistry;

    private DispatchCommandSink commandSink;

    private static final Logger LOGGER = LoggerFactory.getLogger(SsAskRegisteHandler.class);

    private static final int MSG_ID = SSToCS.MsgID.eMsgToCSFromSS_AskRegiste_VALUE;

    private static final int RET_MSG_ID = CSToSS.MsgId.eMsgToSSFromCS_AskRegisteRet_VALUE;

    /** GS 基准 id（对齐 C++ m_un32GSBaseIdx），由 ServerConfig.xml 的 gate.server.id 单一真值注入 */
    private int baseGsId;

    /**
     * 由启动壳显式注入 SS 注册表与 GS 基准 id。
     *
     * @param sceneServerRegistry SceneServer 实例注册表
     * @param baseGsId GS 基准 id（gate.server.id）
     */
    public void configure(SceneServerRegistry sceneServerRegistry, int baseGsId) {
        this.sceneServerRegistry = sceneServerRegistry;
        this.baseGsId = baseGsId;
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
        SSToCS.AskRegiste request;
        if (message instanceof SSToCS.AskRegiste askRegiste) {
            request = askRegiste;
        } else if (message instanceof byte[] bytes) {
            request = SSToCS.AskRegiste.parseFrom(bytes);
        } else if (message instanceof com.google.protobuf.MessageLite messageLite) {
            // 8194 在 GSToCS 命名空间已占用反序列化器（gsid 与 ssid 字段号相同），
            // 这里按 wire 字节重新解析为 SS 语义的消息
            request = SSToCS.AskRegiste.parseFrom(messageLite.toByteArray());
        } else {
            LOGGER.error("Unsupported payload for AskRegiste: {}", message == null ? "null" : message.getClass());
            return;
        }

        int ssid = request.getSsid();
        LOGGER.info("[SsAskRegiste] scene server registered: ssid={}, ip={}, port={}",
            ssid, request.getIp(), request.getPort());

        // 对齐 C++ ICSSSInfo::GetSSID()：把 SS 身份记到连接上，供对账做归属过滤
        SceneServerIdentity.writeSsid(ctx != null ? ctx.channel() : null, ssid);
        // 对齐 C++ CCSKernel::m_pcSSInfoList：登记实例，供建战按实例选路；
        // 注册表运行态只由中心服全局 actor 线程读写，连接线程经具名命令投递
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：SS/GS/GC 入站连接虚拟线程 → 进程全局 actor
        commandSink.accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new SceneServerRegisterCommand(sceneServerRegistry, ssid,
            ctx != null ? ctx.channel() : null));

        CSToSS.AskRegisteRet response = CSToSS.AskRegisteRet.newBuilder()
            .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_AskRegisteRet)
            .setRet(0)
            .setTime(System.currentTimeMillis())
            .setBasegsid(baseGsId)
            .build();
        NetUtils.sendMsg(ctx.channel(), RET_MSG_ID, response);
    }

    @Override
    public int getMessageId() {
        return MSG_ID;
    }

    @Override
    public String getName() {
        return "SsAskRegisteHandler";
    }

    @Override
    public Logger getLogger() {
        return LOGGER;
    }
}
