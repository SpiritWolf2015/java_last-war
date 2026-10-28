package com.gzc.just.play.last.war.robotclient.ai;

import com.gzc.just.play.last.war.robotclient.RobotAI;
import com.gzc.just.play.last.war.robotclient.RobotPlayer;

import java.util.Random;

/**
 * 攻击 AI
 * 对应 C++ 版本的 CPlayerAtkAI
 */
public class AttackAI extends RobotAI {
    private final Random random = new Random();
    
    // 攻击相关参数
    private long lastAttackTime = 0;
    private static final long ATTACK_INTERVAL = 2000; // 攻击间隔 2 秒
    
    public AttackAI(RobotPlayer player) {
        super(player);
    }
    
    @Override
    public int begin() {
        logInfo("Attack AI started");
        return 0;
    }
    
    @Override
    public int update(long currentTime) {
        if (getAIState() == AIState.RUNNING) {
            // 判断是否到达攻击时机
            if (currentTime - lastAttackTime > ATTACK_INTERVAL) {
                // 查找目标
                long targetId = getPlayer().findNearestEnemy();
                if (targetId != -1) {
                    // 执行攻击
                    performAttack(targetId);
                    lastAttackTime = currentTime;
                    
                    // 返回 AI 继续运行
                    setAIState(AIState.RUNNING);
                    return 1;
                }
            }
        }
        
        return 0;
    }
    
    @Override
    public int end() {
        logInfo("Attack AI ended");
        setAIState(AIState.CLEARED);
        return 0;
    }
    
    /**
     * 执行攻击
     */
    private void performAttack(long targetId) {
        logInfo("Robot {} attacking target {}", getPlayer().getRobotId(), targetId);
        
        // 简单的攻击实现
        // 真实实现中这里应向服务器发送攻击消息
        getPlayer().updateHP(10); // 目标 HP 减少 10
    }
}