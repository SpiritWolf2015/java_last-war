package com.gzc.just.play.last.war.sceneserver;

import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.config.SceneConfig;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.common.handler.VirtualThreadServerFramework;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

/**
 * 场景服务器工作线程管理器
 * 重构版本：移除BattleLogicThreadActor，使用EnhancedBattleSessionManager管理虚拟线程战斗会话
 * 对应C++的CSSWorkThreadMgr类，负责管理场景服务器的线程池和战斗逻辑处理
 */
@Component
public class SceneWorkThreadManager {
    private static final Logger logger = LoggerFactory.getLogger(SceneWorkThreadManager.class);
    
    @Autowired
    private SceneConfig sceneConfig;
    
    @Autowired
    private EnhancedBattleSessionManager enhancedBattleSessionManager;
    
    @Autowired
    private GateServerManager gateServerManager;
    
    @Autowired(required = false)
    private VirtualThreadServerFramework virtualThreadServerFramework;
    
    @Autowired
    private com.gzc.just.play.last.war.sceneserver.service.BattleMessageRoutingService battleMessageRoutingService;

    @PostConstruct
    public void init() {
        logger.info("Initializing SceneWorkThreadManager with virtual thread battle sessions");

        // 初始化虚拟线程服务器框架
        if (virtualThreadServerFramework != null) {
            virtualThreadServerFramework.init();
            logger.info("VirtualThreadServerFramework initialized");
        }
        
        logger.info("SceneWorkThreadManager initialized successfully");
    }
    
    @PreDestroy
    public void destroy() {
        logger.info("Destroying SceneWorkThreadManager");
        
        // 清理所有战斗会话
        if (enhancedBattleSessionManager != null) {
            enhancedBattleSessionManager.clearAllBattles();
        }
        
        // 关闭虚拟线程服务器框架
        if (virtualThreadServerFramework != null) {
            virtualThreadServerFramework.shutdown();
        }
        
        logger.info("SceneWorkThreadManager destroyed");
    }

}