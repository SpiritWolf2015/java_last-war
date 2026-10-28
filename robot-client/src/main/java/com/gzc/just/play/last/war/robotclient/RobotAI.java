package com.gzc.just.play.last.war.robotclient;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 机器人 AI 基类
 * 对应 C++ 版本的 CPlayerAI
 */
public abstract class RobotAI {
    private static final Logger log = LoggerFactory.getLogger(RobotAI.class);
    
    // AI 状态枚举
    public enum AIState {
        CLEARED,         // 已清空状态
        RUNNING,         // 运行中状态
        COMPLETE         // 已完成状态
    }
    
    // AI 状态
    private AIState aiState = AIState.CLEARED;
    
    // 机器人玩家引用
    protected final RobotPlayer player;
    
    public RobotAI(RobotPlayer player) {
        this.player = player;
    }
    
    /**
     * 启动 AI
     */
    public abstract int begin();
    
    /**
     * 更新 AI
     */
    public abstract int update(long currentTime);
    
    /**
     * 结束 AI
     */
    public abstract int end();
    
    /**
     * 清空 AI
     */
    public int clear() {
        aiState = AIState.CLEARED;
        return 0; // 返回正常
    }
    
    /**
     * 获取 AI 状态
     */
    public AIState getAIState() {
        return aiState;
    }
    
    /**
     * 设置 AI 状态
     */
    public void setAIState(AIState state) {
        this.aiState = state;
    }
    
    /**
     * 获取机器人玩家引用
     */
    protected RobotPlayer getPlayer() {
        return player;
    }
    
    /**
     * 输出 debug 日志
     */
    protected void logDebug(String message, Object... args) {
        log.debug("Robot {} - AI: {}", getPlayer().getRobotId(), message, args);
    }
    
    /**
     * 输出 info 日志
     */
    protected void logInfo(String message, Object... args) {
        log.info("Robot {} - AI: {}", getPlayer().getRobotId(), message, args);
    }
    
    /**
     * 输出 warn 日志
     */
    protected void logWarn(String message, Object... args) {
        log.warn("Robot {} - AI: {}", getPlayer().getRobotId(), message, args);
    }
    
    /**
     * 输出 error 日志
     */
    protected void logError(String message, Object... args) {
        log.error("Robot {} - AI: {}", getPlayer().getRobotId(), message, args);
    }
}