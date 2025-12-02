package com.gzc.just.play.last.war.allinone.robot;

import com.gzc.just.play.last.war.allinone.robot.SimpleRobotClientProperties;
import com.gzc.just.play.last.war.allinone.robot.SimpleRobotClientManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * All-in-One模式机器人客户端整合组件
 * 只有在robot.client.enabled=true时才会被加载
 */
@Component
@ConditionalOnProperty(prefix = "robot.client", name = "enabled", havingValue = "true")
public class AllInOneRobotIntegration {
    private static final Logger log = LoggerFactory.getLogger(AllInOneRobotIntegration.class);
    
    @Autowired
    private SimpleRobotClientProperties robotProperties;
    
    @Autowired(required = false)
    private SimpleRobotClientManager robotClientManager;
    
    /**
     * 初始化机器人客户端集成
     */
    public AllInOneRobotIntegration() {
        log.info("Robot client integration enabled in All-in-One mode");
        log.info("Maximum robots: {}", robotProperties.getMaxRobots());
        log.info("Initial robots: {}", robotProperties.getInitialCount());
    }
    
    /**
     * 获取机器人统计信息
     */
    public Object getRobotStatistics() {
        if (robotClientManager == null) {
            return "Robot client manager not initialized";
        }
        
        return robotClientManager.getRobotStatistics();
    }
}