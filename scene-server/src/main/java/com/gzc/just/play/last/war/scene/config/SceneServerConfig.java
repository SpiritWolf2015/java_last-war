package com.gzc.just.play.last.war.scene.config;

import com.gzc.just.play.last.war.scene.server.SceneNettyServer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;

/**
 * SceneServer配置类
 */
@Slf4j
@Configuration
public class SceneServerConfig {
    
    private final SceneNettyServer sceneNettyServer;
    
    public SceneServerConfig(SceneNettyServer sceneNettyServer) {
        this.sceneNettyServer = sceneNettyServer;
    }
    
    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        // 当Spring应用准备就绪后，启动Netty服务器
        log.info("SceneServer Spring application ready, starting Netty server...");
        sceneNettyServer.start();
    }
}