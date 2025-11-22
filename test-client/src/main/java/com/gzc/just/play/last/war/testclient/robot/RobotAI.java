package com.gzc.just.play.last.war.testclient.robot;

/**
 * 机器人AI基类 - 对应C++的CPlayerAI
 * 
 * 主要职责:
 * 1. 定义AI的生命周期
 * 2. 提供AI行为的基础框架
 * 3. 支持多种AI类型(移动、攻击、吸收等)
 */
public abstract class RobotAI {
    
    public enum AIState {
        /**
         * 已清空
         */
        CLEARED,
        
        /**
         * 运行中
         */
        RUNNING,
        
        /**
         * 已完成
         */
        COMPLETE
    }
    
    protected RobotPlayer player;
    protected AIState aiState = AIState.CLEARED;
    protected long beginTime = 0;
    
    public RobotAI(RobotPlayer player) {
        this.player = player;
    }
    
    /**
     * 初始化AI
     */
    public int begin(RobotAIData data) {
        if (data == null) {
            return -1;
        }
        aiState = AIState.RUNNING;
        beginTime = System.currentTimeMillis();
        return 0;
    }
    
    /**
     * 更新AI逻辑
     */
    public abstract int update(long currentTime);
    
    /**
     * 结束AI
     */
    public abstract int end();
    
    /**
     * 清理AI资源
     */
    public int clear() {
        aiState = AIState.CLEARED;
        return 0;
    }
    
    public AIState getAIState() {
        return aiState;
    }
    
    public RobotPlayer getPlayer() {
        return player;
    }
    
    public long getBeginTime() {
        return beginTime;
    }
    
    /**
     * AI数据类
     */
    public static class RobotAIData {
        public long targetId;
        public int skillId;
        public int priority;
        
        public RobotAIData(long targetId, int skillId, int priority) {
            this.targetId = targetId;
            this.skillId = skillId;
            this.priority = priority;
        }
    }
}
