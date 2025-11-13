package com.gzc.just.play.last.war.scene.config;

import com.gzc.just.play.last.war.scene.server.SceneNettyServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;

/**
 * SceneServeréç½®ç±?
 */
@Configuration
public class SceneServerConfig {
    private static final Logger log = LoggerFactory.getLogger(SceneServerConfig.class);

    
    private final SceneNettyServer sceneNettyServer;
    
    public SceneServerConfig(SceneNettyServer sceneNettyServer) {
        this.sceneNettyServer = sceneNettyServer;
    }
    
    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        // å½Springåºç¨åå¤å°±ç»ªåï¼å¯å¨Nettyæå¡å?
        log.info("SceneServer Spring application ready, starting Netty server...");
        sceneNettyServer.start();
    }
}
