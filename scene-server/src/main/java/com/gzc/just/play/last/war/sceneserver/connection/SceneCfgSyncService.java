package com.gzc.just.play.last.war.sceneserver.connection;

import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import io.netty.channel.ChannelHandlerContext;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.common.annotation.MessageHandler;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.common.handler.MessageHandlerManager;
import com.gzc.just.play.last.war.common.thread.VirtualExecutors;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;
import com.gzc.just.play.last.war.sceneserver.SceneNettyServer;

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
@Component
@Profile("!test")
public class SceneCfgSyncService {

    private static final Logger logger = LoggerFactory.getLogger(SceneCfgSyncService.class);

    private static final int MSG_ASK_REGISTE = SSToCS.MsgID.eMsgToCSFromSS_AskRegiste_VALUE;
    private static final int MSG_ASK_ALL_CFG_LIST = SSToCS.MsgID.eMsgToCSFromSS_AskAllCfgList_VALUE;
    private static final int MSG_ASK_REGISTE_RET = CSToSS.MsgId.eMsgToSSFromCS_AskRegisteRet_VALUE;

    private final ServerConnectionManager connectionManager;
    private final SceneNettyServer sceneNettyServer;
    private final int ssid;
    private final String host;
    private final int port;
    private final String userpwd;

    private final AtomicBoolean registered = new AtomicBoolean(false);
    private final AtomicBoolean cfgRequested = new AtomicBoolean(false);
    private final ScheduledExecutorService scheduler =
            VirtualExecutors.newVirtualScheduledExecutor("scene-cfg-sync");

    public SceneCfgSyncService(@org.springframework.beans.factory.annotation.Qualifier(
            com.gzc.just.play.last.war.sceneserver.config.SceneConnectionManagerConfig.BEAN_NAME)
            ServerConnectionManager connectionManager,
                               SceneNettyServer sceneNettyServer,
                               @Value("${scene.server.id:1}") int ssid,
                               @Value("${scene.server.host:127.0.0.1}") String host,
                               @Value("${scene.server.port:51001}") int port,
                               @Value("${scene.server.password:scene_password}") String userpwd) {
        this.connectionManager = connectionManager;
        this.sceneNettyServer = sceneNettyServer;
        this.ssid = ssid;
        this.host = host;
        this.port = port;
        this.userpwd = userpwd;
    }

      @PostConstruct
      public void init() {
          // all-in-one 下 ServerConnectionManager 是进程级单例，必须以本地身份注册，
          // 否则会顶掉 GateServer 的注册（登录回包 24581 被丢弃）。
          connectionManager.registerServerMessageHandler(
                  ServerConnectionManager.ServerType.SCENE_SERVER,
                  new ServerConnectionManager.ServerMessageHandler() {
                      @Override
                      public boolean owns(ServerConnectionManager.ServerType sourceType, int messageId) {
                          return SceneCfgSyncService.this.owns(sourceType, messageId);
                      }

                      @Override
                      public void handle(ServerConnectionManager.ServerType sourceType, int messageId,
                                         byte[] messageData, ChannelHandlerContext ctx) {
                          SceneCfgSyncService.this.onServerMessage(sourceType, messageId, messageData, ctx);
                      }
                  });
        scheduler.scheduleAtFixedRate(this::tryRegister, 0, 3, TimeUnit.SECONDS);
        logger.info("[SceneCfgSync] started, ssid={}, host={}, port={}", ssid, host, port);
    }

    @PreDestroy
    public void destroy() {
        scheduler.shutdownNow();
    }

    /** 连接就绪后发送一次 AskRegiste（对应 C++ CentralSession::SendInitData） */
    private void tryRegister() {
        if (registered.get()) {
            return;
        }
        try {
            if (!connectionManager.hasServerConfig(ServerConnectionManager.ServerType.CENTRAL_SERVER)) {
                return;
            }
            SSToCS.AskRegiste request = SSToCS.AskRegiste.newBuilder()
                    .setMgsid(SSToCS.MsgID.eMsgToCSFromSS_AskRegiste)
                    .setSsid(ssid)
                    .setIp(host)
                    .setPort(port)
                    .setUserpwd(userpwd)
                    .build();
            connectionManager.sendMsg(ServerConnectionManager.ServerType.CENTRAL_SERVER,
                    MSG_ASK_REGISTE, request);
            logger.info("[SceneCfgSync] sent AskRegiste to CentralServer, ssid={}", ssid);
        } catch (Exception e) {
            logger.warn("[SceneCfgSync] send AskRegiste failed, retry later", e);
        }
    }

      /**
       * 本服务器是否拥有这条服务器间消息。
       *
       * 判定与客户端消息分发一致：以 (发送方 namespace, msgId) 为键查 SceneServer 的 handler 注册表，
       * 而不是按注册顺序抢。AskRegisteRet 属于握手消息，由本服务直接承接。
       */
      boolean owns(ServerConnectionManager.ServerType sourceType, int messageId) {
          if (sourceType == ServerConnectionManager.ServerType.CENTRAL_SERVER
                  && messageId == MSG_ASK_REGISTE_RET) {
              return true;
          }
          MessageHandlerManager handlerManager = sceneNettyServer.getHandlerManager();
          return handlerManager != null
                  && handlerManager.getHandler(messageId, toPeer(sourceType)) != null;
      }

      /** CS 侧通过本连接下发消息的入口（仅在 owns() 判定归属 SceneServer 后被调用） */
      void onServerMessage(ServerConnectionManager.ServerType sourceType, int messageId,
                           byte[] messageData, ChannelHandlerContext ctx) {
          if (sourceType == ServerConnectionManager.ServerType.CENTRAL_SERVER
                  && messageId == MSG_ASK_REGISTE_RET) {
              registered.set(true);
              logger.info("[SceneCfgSync] AskRegisteRet received, scene registered to CentralServer");
              requestAllCfgOnce();
              return;
          }
          MessageHandlerManager handlerManager = sceneNettyServer.getHandlerManager();
          if (handlerManager == null) {
              logger.warn("[SceneCfgSync] handler manager unavailable, drop msgId={} from {}",
                      messageId, sourceType);
              return;
          }
          handlerManager.processMessage(messageId, messageData, ctx, toPeer(sourceType));
      }

    /** IfInitAll 语义：只在首次建立后请求一次全量配置 */
    private void requestAllCfgOnce() {
        if (!cfgRequested.compareAndSet(false, true)) {
            return;
        }
        try {
            SSToCS.AskAllCfgList request = SSToCS.AskAllCfgList.newBuilder()
                    .setMgsid(SSToCS.MsgID.eMsgToCSFromSS_AskAllCfgList)
                    .build();
            connectionManager.sendMsg(ServerConnectionManager.ServerType.CENTRAL_SERVER,
                    MSG_ASK_ALL_CFG_LIST, request);
            logger.info("[SceneCfgSync] sent AskAllCfgList to CentralServer");
        } catch (Exception e) {
            logger.error("[SceneCfgSync] send AskAllCfgList failed", e);
            cfgRequested.set(false);
        }
    }

    /** 服务器间消息的发送方：CS→SS 为 CS，GS→SS 为 GS */
    private static MessageHandler.MessagePeer toPeer(ServerConnectionManager.ServerType sourceType) {
        if (sourceType == null) {
            return MessageHandler.MessagePeer.GS;
        }
        return switch (sourceType) {
            case CENTRAL_SERVER -> MessageHandler.MessagePeer.CS;
            case SCENE_SERVER -> MessageHandler.MessagePeer.SS;
            default -> MessageHandler.MessagePeer.GS;
        };
    }
}
