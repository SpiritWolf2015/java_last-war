package com.gzc.just.play.last.war.robotclient.ai;

import com.gzc.just.play.last.war.robotclient.RobotAI;
import com.gzc.just.play.last.war.robotclient.RobotPlayer;

import java.util.Random;

/**
 * 技能释放 AI
 * 对应 C++ 版本的 CPlayerSkillUseAI
 */
public class SkillUseAI extends RobotAI {
    private final Random random = new Random();
    
    // 技能释放相关参数
    private long lastSkillTime = 0;
    private static final long SKILL_INTERVAL = 5000; // 技能释放间隔 5 秒
    
    public SkillUseAI(RobotPlayer player) {
        super(player);
    }
    
    @Override
    public int begin() {
        logInfo("Skill Use AI started");
        return 0;
    }
    
    @Override
    public int update(long currentTime) {
        if (getAIState() == AIState.RUNNING) {
            // 判断是否到达释放技能的时机
            if (currentTime - lastSkillTime > SKILL_INTERVAL) {
                // 随机释放一个技能
                performRandomSkill();
                lastSkillTime = currentTime;
                
                // 返回 AI 继续运行
                setAIState(AIState.RUNNING);
                return 1;
            }
        }
        
        return 0;
    }
    
    @Override
    public int end() {
        logInfo("Skill Use AI ended");
        setAIState(AIState.CLEARED);
        return 0;
    }
    
    /**
     * 随机释放技能
     */
    private void performRandomSkill() {
        // 获取可用技能
        var availableSkills = getPlayer().getAvailableSkills();
        
        if (availableSkills.isEmpty()) {
            logWarn("No skills available for robot {}", getPlayer().getRobotId());
            return;
        }
        
        // 随机选取一个技能
        var skill = availableSkills.get(random.nextInt(availableSkills.size()));
        
        logInfo("Robot {} using skill {}", getPlayer().getRobotId(), skill.skillName);
        
        // 简单的技能实现
        // 真实实现中这里应向服务器发送技能使用消息
        getPlayer().updateMP(getPlayer().getMp() - skill.manaCost); // 扣除 MP
    }
}