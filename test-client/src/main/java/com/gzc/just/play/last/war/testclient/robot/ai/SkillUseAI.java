package com.gzc.just.play.last.war.testclient.robot.ai;

import com.gzc.just.play.last.war.testclient.robot.*;

/**
 * 技能使用AI
 */
public class SkillUseAI extends RobotAI {
    
    private int skillId = -1;
    private long targetId = -1;
    private int skillCastTime = 1000; // 技能施放时间(毫秒)
    private long castStartTime = 0;
    
    public SkillUseAI(RobotPlayer player) {
        super(player);
    }
    
    @Override
    public int begin(RobotAIData data) {
        int result = super.begin(data);
        if (result != 0) {
            return result;
        }
        
        if (data != null) {
            this.skillId = data.skillId;
            this.targetId = data.targetId;
        }
        
        castStartTime = System.currentTimeMillis();
        
        // 发送技能释放请求给服务器
        sendSkillCastRequest();
        
        return 0;
    }
    
    @Override
    public int update(long currentTime) {
        if (aiState != AIState.RUNNING) {
            return -1;
        }
        
        // 检查技能是否施放完毕
        long elapsed = currentTime - castStartTime;
        if (elapsed >= skillCastTime) {
            aiState = AIState.COMPLETE;
            player.updateState(RobotPlayer.PlayerState.IDLE,
                player.getPosX(), player.getPosY(), player.getPosZ());
            return 0;
        }
        
        player.updateState(RobotPlayer.PlayerState.USING_SKILL,
            player.getPosX(), player.getPosY(), player.getPosZ());
        
        return 0;
    }
    
    @Override
    public int end() {
        return 0;
    }
    
    /**
     * 发送技能释放请求
     */
    private void sendSkillCastRequest() {
        // TODO: 实现发送技能释放请求给服务器
        // 这里应该序列化并发送消息
    }
    
    public void setSkillId(int skillId) {
        this.skillId = skillId;
    }
    
    public void setTargetId(long targetId) {
        this.targetId = targetId;
    }
    
    public void setSkillCastTime(int castTime) {
        this.skillCastTime = castTime;
    }
}
