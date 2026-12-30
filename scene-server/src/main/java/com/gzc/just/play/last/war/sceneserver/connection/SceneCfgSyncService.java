package com.gzc.just.play.last.war.sceneserver.connection;

import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.inject.Inject;
import javax.inject.Named;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.actor.ThreadDispatchRoute;
import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.connection.ConnectionServerType;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.handler.MessageHandlerManager;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.common.thread.VirtualExecutors;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;
import com.gzc.just.play.last.war.sceneserver.SceneNettyServerAccess;
import com.gzc.just.play.last.war.sceneserver.config.SceneConnectionManagerConfig;
import com.gzc.just.play.last.war.sceneserver.process.GlobalActorCommandSink;

/**
 * SceneServer 与 CentralServer 的配置同步握手。
 *
 * 移植 C++：CentralSession::SendInitData（发 SSToCS.AskRegiste 8194）→
 * 收到 CSToSS.AskRegisteRet(16386) 置已初始化 → OnRealEstablish 后
 * SSWorkThreadMgr 发一次 SSToCS.AskAllCfgList(8199)（IfInitAll 语义，重连不重发）。
 *
 * 同时承接 CS 通过这条连接下发的配置消息，按发送方 CS 分发到对应的
 * Notify*CfgList handler。
 */
public class SceneCfgSyncService implements ProcessService,
    SceneCfgSyncTryRegisterSink, SceneCfgSyncServerMessageSink {

    private static final Logger LOGGER = LoggerFactory.getLogger(SceneCfgSyncService.class);

    private final ServerConnectionManager connectionManager;

    private final SceneNettyServerAccess sceneNettyServer;

    private final int ssid;

    private final String host;

    private final int port;

    private final String userpwd;

    /** 握手状态仅由进程全局 actor 线程读写，SHALL NOT 回添原子类。 */
    private boolean registered;

    /** 握手状态仅由进程全局 actor 线程读写，SHALL NOT 回添原子类。 */
    private boolean cfgRequested;

    private final ScheduledExecutorService scheduler =
        VirtualExecutors.newVirtualScheduledExecutor("scene-cfg-sync");

    /** 进程全局 actor 命令通道，由图入口在初始化后显式注入。 */
    private GlobalActorCommandSink globalActor;

    @Inject
    public SceneCfgSyncService(
        @Named(SceneConnectionManagerConfig.BEAN_NAME) ServerConnectionManager connectionManager,
        SceneNettyServerAccess sceneNettyServer,
        @Named("sceneServerId") int ssid,
        @Named("sceneBindHost") String host,
        @Named("sceneServerPort") int port,
        @Named("sceneServerPassword") String userpwd) {
        this.connectionManager = connectionManager;
        this.sceneNettyServer = sceneNettyServer;
        this.ssid = ssid;
        this.host = host;
        this.port = port;
        this.userpwd = userpwd;
    }

    public void init() {
        // all-in-one 下 ServerConnectionManager 是进程级单例，必须以本地身份注册，
        // 否则会顶掉 GateServer 的注册（登录回包 24581 被丢弃）。
        connectionManager.registerServerMessageHandler(
            ConnectionServerType.SCENE_SERVER,
            new SceneCfgSyncMessageHandler(this));
        scheduler.scheduleAtFixedRate(new TryRegisterTask(this), 0, 3, TimeUnit.SECONDS);
        LOGGER.info("[SceneCfgSync] started, ssid={}, host={}, port={}", ssid, host, port);
    }

    public void destroy() {
        scheduler.shutdownNow();
    }

    /**
     * 由图入口注入进程全局 actor 命令通道。
     *
     * @param globalActor 全局 actor 命令投递窄接口
     */
    public void setGlobalActor(GlobalActorCommandSink globalActor) {
        this.globalActor = globalActor;
    }

    /** 调度线程只投递具名命令，SHALL NOT 就地读 registered。 */
    void submitTryRegister() {
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：GS/CS 入站连接线程 → 进程全局 actor
        globalActor.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS, new SceneCfgSyncTryRegisterCommand(this));
    }

    /** 入站连接线程只投递具名命令，SHALL NOT 就地写 registered / cfgRequested。 */
    void submitServerMessage(ConnectionServerType sourceType, int messageId,
        byte[] messageData, ChannelHandlerContext ctx) {
        // @ThreadDispatch(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS)：GS/CS 入站连接线程 → 进程全局 actor
        globalActor.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
            new SceneCfgSyncServerMessageCommand(this, sourceType, messageId, messageData, ctx));
    }

    /** 连接就绪后发送一次 AskRegiste（对应 C++ CentralSession::SendInitData），仅在 owner 线程内执行。 */
    @Override
    public void tryRegisterInOwnerThread() {
        if (registered) {
            return;
        }
        connectionManager.queryServerConfig(ConnectionServerType.CENTRAL_SERVER,
            new SceneCfgConfigReadyCallback(this));
    }

    /** 配置就绪回调入口：只投递具名命令把发送动作收回场景服进程全局 actor。 */
    public void submitRegisterIfConfigReady(boolean ready) {
        if (ready) {
            globalActor.submit(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,
                new SceneCfgSyncRegisterCommand(this));
        }
    }

    @Override
    public void registerInOwnerThread() {
        if (registered) {
            return;
        }
        try {
            SSToCS.AskRegiste request = SSToCS.AskRegiste.newBuilder()
                .setMgsid(SSToCS.MsgID.eMsgToCSFromSS_AskRegiste)
                .setSsid(ssid)
                .setIp(host)
                .setPort(port)
                .setUserpwd(userpwd)
                .build();
            connectionManager.sendMsg(ConnectionServerType.CENTRAL_SERVER,
                SceneCfgSyncConsts.MSG_ASK_REGISTE, request);
            LOGGER.info("[SceneCfgSync] sent AskRegiste to CentralServer, ssid={}", ssid);
        } catch (Exception e) {
            LOGGER.warn("[SceneCfgSync] send AskRegiste failed, retry later", e);
        }
    }

    /**
     * 本服务器是否拥有这条服务器间消息。
     *
     * 判定与客户端消息分发一致：以 (发送方 namespace, msgId) 为键查 SceneServer 的 handler 注册表，
     * 而不是按注册顺序抢。AskRegisteRet 属于握手消息，由本服务直接承接。
     */
    boolean owns(ConnectionServerType sourceType, int messageId) {
        if (sourceType == ConnectionServerType.CENTRAL_SERVER
            && messageId == SceneCfgSyncConsts.MSG_ASK_REGISTE_RET) {
            return true;
        }
        MessageHandlerManager handlerManager = sceneNettyServer.getHandlerManager();
        return handlerManager != null
            && handlerManager.getHandler(messageId, toPeer(sourceType)) != null;
    }

    /** CS 侧通过本连接下发消息的入口，仅在 owns() 判定归属后在 owner 线程内执行。 */
    @Override
    public void onServerMessageInOwnerThread(ConnectionServerType sourceType, int messageId,
        byte[] messageData, ChannelHandlerContext ctx) {
        if (sourceType == ConnectionServerType.CENTRAL_SERVER
            && messageId == SceneCfgSyncConsts.MSG_ASK_REGISTE_RET) {
            registered = true;
            LOGGER.info("[SceneCfgSync] AskRegisteRet received, scene registered to CentralServer");
            requestAllCfgOnce();
            return;
        }
        MessageHandlerManager handlerManager = sceneNettyServer.getHandlerManager();
        if (handlerManager == null) {
            LOGGER.warn("[SceneCfgSync] handler manager unavailable, drop msgId={} from {}",
                messageId, sourceType);
            return;
        }
        handlerManager.processMessage(messageId, messageData, ctx, toPeer(sourceType));
    }

    /** IfInitAll 语义：只在首次建立后请求一次全量配置 */
    private void requestAllCfgOnce() {
        if (cfgRequested) {
            return;
        }
        cfgRequested = true;
        try {
            SSToCS.AskAllCfgList request = SSToCS.AskAllCfgList.newBuilder()
                .setMgsid(SSToCS.MsgID.eMsgToCSFromSS_AskAllCfgList)
                .build();
            connectionManager.sendMsg(ConnectionServerType.CENTRAL_SERVER,
                SceneCfgSyncConsts.MSG_ASK_ALL_CFG_LIST, request);
            LOGGER.info("[SceneCfgSync] sent AskAllCfgList to CentralServer");
        } catch (Exception e) {
            LOGGER.error("[SceneCfgSync] send AskAllCfgList failed", e);
            cfgRequested = false;
        }
    }

    /** 服务器间消息的发送方：CS→SS 为 CS，GS→SS 为 GS */
    private static MessagePeer toPeer(ConnectionServerType sourceType) {
        if (sourceType == null) {
            return MessagePeer.GS;
        }
        if (sourceType == ConnectionServerType.CENTRAL_SERVER) {
            return MessagePeer.CS;
        }
        if (sourceType == ConnectionServerType.SCENE_SERVER) {
            return MessagePeer.SS;
        }
        return MessagePeer.GS;
    }
}
