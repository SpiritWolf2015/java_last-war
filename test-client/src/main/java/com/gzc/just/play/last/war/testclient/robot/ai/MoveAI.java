package com.gzc.just.play.last.war.testclient.robot.ai;

import com.gzc.just.play.last.war.testclient.robot.*;

/**
 * 移动AI - 对应C++的CPlayerMoveAI
 */
public class MoveAI extends RobotAI {
    
    private double targetX;
    private double targetY;
    private double targetZ;
    private double speed = 10.0; // 每秒移动距离
    private long moveStartTime = 0;
    
    public MoveAI(RobotPlayer player) {
        super(player);
    }
    
    @Override
    public int begin(RobotAIData data) {
        int result = super.begin(data);
        if (result != 0) {
            return result;
        }
        
        moveStartTime = System.currentTimeMillis();
        
        // 生成随机目标点
        double currentX = player.getPosX();
        double currentY = player.getPosY();
        double currentZ = player.getPosZ();
        
        targetX = currentX + (Math.random() - 0.5) * 100;
        targetY = currentY + (Math.random() - 0.5) * 100;
        targetZ = currentZ;
        
        return 0;
    }
    
    @Override
    public int update(long currentTime) {
        if (aiState != AIState.RUNNING) {
            return -1;
        }
        
        double currentX = player.getPosX();
        double currentY = player.getPosY();
        double currentZ = player.getPosZ();
        
        // 计算距离
        double dx = targetX - currentX;
        double dy = targetY - currentY;
        double dz = targetZ - currentZ;
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        
        // 检查是否到达目标
        if (distance < 1.0) {
            aiState = AIState.COMPLETE;
            player.updateState(RobotPlayer.PlayerState.IDLE, targetX, targetY, targetZ);
            return 0;
        }
        
        // 计算移动距离
        long elapsed = currentTime - moveStartTime;
        double moveDistance = speed * (elapsed / 1000.0);
        
        if (moveDistance >= distance) {
            // 到达目标
            player.updateState(RobotPlayer.PlayerState.IDLE, targetX, targetY, targetZ);
            aiState = AIState.COMPLETE;
            return 0;
        }
        
        // 计算新位置
        double ratio = moveDistance / distance;
        double newX = currentX + dx * ratio;
        double newY = currentY + dy * ratio;
        double newZ = currentZ + dz * ratio;
        
        player.updateState(RobotPlayer.PlayerState.MOVING, newX, newY, newZ);
        
        return 0;
    }
    
    @Override
    public int end() {
        return 0;
    }
    
    public void setTargetPosition(double x, double y, double z) {
        this.targetX = x;
        this.targetY = y;
        this.targetZ = z;
    }
    
    public void setSpeed(double speed) {
        this.speed = speed;
    }
}
