package com.gzc.just.play.last.war.manager;

import com.gzc.just.play.last.war.game.GameUnit;
import com.gzc.just.play.last.war.game.PassiveSkill;
import com.gzc.just.play.last.war.game.PassiveSkillType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 被动技能管理器
 * 对应C++中的CSSPassiveSkillMgr
 */
public class PassiveSkillManager {
    private static final Logger logger = LoggerFactory.getLogger(PassiveSkillManager.class);
    
    private final BattleManager battleManager;
    private final List<PassiveSkill> passiveSkills = new CopyOnWriteArrayList<>();
    
    public PassiveSkillManager(BattleManager battleManager) {
        this.battleManager = battleManager;
    }
    
    /**
     * 更新被动技能
     */
    public void update(long currentTime, long deltaTime) {
        passiveSkills.removeIf(skill -> {
            try {
                skill.update(currentTime, deltaTime);
                return skill.isFinished();
            } catch (Exception e) {
                logger.error("PassiveSkill update error", e);
                return true;
            }
        });
    }
    
    /**
     * 添加被动技能
     */
    public void addPassiveSkill(PassiveSkill skill) {
        passiveSkills.add(skill);
        skill.start();
    }
    
    /**
     * 移除被动技能
     */
    public void removePassiveSkill(int uniqueId) {
        passiveSkills.removeIf(skill -> skill.getUniqueId() == uniqueId);
    }
    
    /**
     * 触发被动技能
     */
    public void triggerPassiveSkills(PassiveSkillType type, GameUnit trigger, 
                                    GameUnit target, int para1, int para2, int para3) {
        for (PassiveSkill skill : passiveSkills) {
            if (skill.getType() == type && skill.getOwner() == trigger) {
                try {
                    skill.onTrigger(type, target, para1, para2, para3);
                } catch (Exception e) {
                    logger.error("Trigger passive skill error", e);
                }
            }
        }
    }
    
    /**
     * 清除所有被动技能
     */
    public void clearAllPassiveSkills() {
        passiveSkills.clear();
    }
}