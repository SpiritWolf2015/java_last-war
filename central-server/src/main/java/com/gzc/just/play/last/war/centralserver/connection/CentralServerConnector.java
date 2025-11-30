package com.gzc.just.play.last.war.centralserver.connection;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;

import lombok.RequiredArgsConstructor;

import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;

import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;

import jakarta.annotation.PreDestroy;



@Slf4j

@Component("central-centralServerConnector")
@RequiredArgsConstructor

public class CentralServerConnector {

    

    private final ServerConnectionManager connectionManager;

    

    @Value("${scene.server.host:127.0.0.1}")

    private String sceneServerHost;

    

    @Value("${scene.server.port:50001}")

    private int sceneServerPort;

    

    @Value("${login.server.host:127.0.0.1}")

    private String loginServerHost;

    

    @Value("${login.server.port:30001}")

    private int loginServerPort;

    

    @Value("${balance.server.host:127.0.0.1}")

    private String balanceServerHost;

    

    @Value("${balance.server.port:7001}")

    private int balanceServerPort;

    

    @PostConstruct

    public void initializeConnections() {

        log.info("Initializing CentralServer connections...");

        

        connectionManager.registerServerConfig(

                ServerConnectionManager.ServerType.SCENE_SERVER,

                new ServerConnectionManager.ServerConfig(sceneServerHost, sceneServerPort)

        );

        

        connectionManager.registerServerConfig(

                ServerConnectionManager.ServerType.LOGIN_SERVER,

                new ServerConnectionManager.ServerConfig(loginServerHost, loginServerPort)

        );

        

        connectionManager.registerServerConfig(

                ServerConnectionManager.ServerType.BALANCE_SERVER,

                new ServerConnectionManager.ServerConfig(balanceServerHost, balanceServerPort)

        );

        

        // 在all-in-one模式下，延迟连接以确保服务器先启动
        if (isAllInOneMode()) {
            log.info("Detected all-in-one mode, delaying connection establishment...");
            // 延迟10秒再建立连接
            scheduleDelayedConnection();
        } else {
            establishConnections();
        }

        

        connectionManager.startHeartbeat();

        

        log.info("CentralServer connections initialization completed");

    }

    

    private void establishConnections() {

        connectionManager.connectToServer(ServerConnectionManager.ServerType.SCENE_SERVER)

                .thenAccept(channel -> log.info("Connected to SceneServer"))

                .exceptionally(throwable -> {

                    log.error("Failed to connect to SceneServer", throwable);

                    return null;

                });

        

        connectionManager.connectToServer(ServerConnectionManager.ServerType.LOGIN_SERVER)

                .thenAccept(channel -> log.info("Connected to LoginServer"))

                .exceptionally(throwable -> {

                    log.error("Failed to connect to LoginServer", throwable);

                    return null;

                });

        

        connectionManager.connectToServer(ServerConnectionManager.ServerType.BALANCE_SERVER)

                .thenAccept(channel -> log.info("Connected to BalanceServer"))

                .exceptionally(throwable -> {

                    log.error("Failed to connect to BalanceServer", throwable);

                    return null;

                });

    }

    

    /**
     * 检查是否为all-in-one模式
     * @return 是否为all-in-one模式
     */
    private boolean isAllInOneMode() {
        String activeProfile = System.getProperty("spring.profiles.active", "");
        return activeProfile.contains("allinone") || activeProfile.contains("dev-all-in-one");
    }
    
    /**
     * 延迟连接建立
     */
    private void scheduleDelayedConnection() {
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        
        scheduler.schedule(() -> {
            log.info("Attempting to establish connections after delay...");
            establishConnectionsWithRetry();
        }, 10, TimeUnit.SECONDS); // 延迟10秒
        
        scheduler.shutdown();
    }
    
    /**
     * 带重试的连接建立
     */
    private void establishConnectionsWithRetry() {
        // 先检查SceneServer是否已经启动
        if (!isServerReady("127.0.0.1", 50001)) {
            log.info("SceneServer not yet ready, will retry later");
            scheduleRetryConnect();
            return;
        }
        
        // 先检查LoginServer是否已经启动
        if (!isServerReady("127.0.0.1", 30001)) {
            log.info("LoginServer not yet ready, will retry later");
            scheduleRetryConnect();
            return;
        }
        
        // 先检查BalanceServer是否已经启动
        if (!isServerReady("127.0.0.1", 7001)) {
            log.info("BalanceServer not yet ready, will retry later");
            scheduleRetryConnect();
            return;
        }
        
        // 所有依赖服务器都已准备就绪，建立连接
        establishConnections();
    }
    
    /**
     * 检查服务器是否已准备就绪
     * @param host 主机地址
     * @param port 端口号
     * @return 是否准备就绪
     */
    private boolean isServerReady(String host, int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), 2000); // 2秒超时
            return true;
        } catch (IOException e) {
            return false;
        }
    }
    
    /**
     * 安排重试连接
     */
    private void scheduleRetryConnect() {
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        
        scheduler.schedule(() -> {
            establishConnectionsWithRetry();
        }, 5, TimeUnit.SECONDS); // 5秒后重试
        
        scheduler.shutdown();
    }

    @PreDestroy

    public void shutdown() {

        log.info("Shutting down CentralServer connections...");

        connectionManager.shutdown();

        log.info("CentralServer connections shutdown completed");

    }

}
