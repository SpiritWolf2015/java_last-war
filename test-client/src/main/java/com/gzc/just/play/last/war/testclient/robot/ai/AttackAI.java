package com.gzc.just.play.last.war.testclient.robot.ai;

import com.gzc.just.play.last.war.testclient.robot.*;

/**
 * 攻击AI - 对应C++的CPlayerAtkAI
 */
public class AttackAI extends RobotAI {
    
    private long targetId = -1;
    private int attackCount = 0;
    private int maxAttackCount = 3;
    private long lastAttackTime = 0;
    private long attackInterval = 1000; // 攻击间隔(毫秒)
    
    public AttackAI(RobotPlayer player) {
        super(player);
    }
    
    @Override
    public int begin(RobotAIData data) {
        int result = super.begin(data);
        if (result != 0) {
            return result;
        }
        
        if (data != null) {
            this.targetId = data.targetId;
        }
        
        this.attackCount = 0;
        this.lastAttackTime = System.currentTimeMillis();
        
        return 0;
    }
    
    @Override
    public int update(long currentTime) {
        if (aiState != AIState.RUNNING) {
            return -1;
        }
        
        // 检查是否攻击冷却完毕
        if (currentTime - lastAttackTime < attackInterval) {
            return 0;
        }
        
        // 执行攻击
        performAttack();
        lastAttackTime = currentTime;
        attackCount++;
        
        // 检查是否完成
        if (attackCount >= maxAttackCount) {
            aiState = AIState.COMPLETE;
            player.updateState(RobotPlayer.PlayerState.IDLE, 
                player.getPosX(), player.getPosY(), player.getPosZ());
            return 0;
        }
        
        return 0;
    }
    
    @Override
    public int end() {
        return 0;
    }
    
    /**
     * 执行攻击动作
     */
    private void performAttack() {
        player.updateState(RobotPlayer.PlayerState.ATTACKING,
            player.getPosX(), player.getPosY(), player.getPosZ());
        
        // 这里应该发送攻击消息给服务器
        // 目前只是模拟客户端行为
    }
    
    public void setTargetId(long targetId) {
        this.targetId = targetId;
    }
    
    public void setMaxAttackCount(int count) {
        this.maxAttackCount = count;
    }
    
    public void setAttackInterval(long interval) {
        this.attackInterval = interval;
    }
}
