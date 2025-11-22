package com.gzc.just.play.last.war.sceneserver.skill;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collection;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * SkillManager 技能管理器测试
 * 
 * 测试技能的学习、遗忘、升级、释放、冷却等功能
 * 
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-11-22
 */
@DisplayName("SkillManager 技能管理系统测试")
@ExtendWith(MockitoExtension.class)
class SkillManagerTest {
    
    @Mock
    private GameUnit owner;
    
    private SkillManager skillManager;
    private Skill testSkill;
    
    @BeforeEach
    void setUp() {
        skillManager = new SkillManager(owner);
        testSkill = new Skill();
        testSkill.setSkillId(1);
        testSkill.setName("火球术");
        testSkill.setSkillLevel(1);
        testSkill.setManaCost(100);
        testSkill.setCooldown(5000);
        
        when(owner.getCurrentMana()).thenReturn(200);
    }
    
    @Test
    @DisplayName("学习技能")
    void testLearnSkill() {
        skillManager.learnSkill(testSkill);
        
        assertThat(skillManager.getSkillCount()).isEqualTo(1);
        assertThat(skillManager.getSkill(1)).isNotNull();
        assertThat(skillManager.getSkill(1).getName()).isEqualTo("火球术");
    }
    
    @Test
    @DisplayName("无法学习重复的技能")
    void testLearnDuplicateSkill() {
        skillManager.learnSkill(testSkill);
        skillManager.learnSkill(testSkill);
        
        // 仍然只有一个技能
        assertThat(skillManager.getSkillCount()).isEqualTo(1);
    }
    
    @Test
    @DisplayName("遗忘技能")
    void testForgetSkill() {
        skillManager.learnSkill(testSkill);
        skillManager.forgetSkill(1);
        
        assertThat(skillManager.getSkillCount()).isEqualTo(0);
        assertThat(skillManager.getSkill(1)).isNull();
    }
    
    @Test
    @DisplayName("升级技能")
    void testUpgradeSkill() {
        skillManager.learnSkill(testSkill);
        skillManager.upgradeSkill(1, 2);
        
        Skill upgraded = skillManager.getSkill(1);
        assertThat(upgraded.getSkillLevel()).isEqualTo(3);
    }
    
    @Test
    @DisplayName("升级不存在的技能")
    void testUpgradeNonExistentSkill() {
        skillManager.upgradeSkill(999, 1);
        
        // 不应该抛出异常
        assertThat(skillManager.getSkillCount()).isEqualTo(0);
    }
    
    @Test
    @DisplayName("检查是否可以释放技能")
    void testCanCastSkill() {
        skillManager.learnSkill(testSkill);
        
        assertThat(skillManager.canCastSkill(1)).isTrue();
    }
    
    @Test
    @DisplayName("检查不存在的技能是否可以释放")
    void testCanCastNonExistentSkill() {
        assertThat(skillManager.canCastSkill(999)).isFalse();
    }
    
    @Test
    @DisplayName("释放技能")
    void testCastSkill() {
        skillManager.learnSkill(testSkill);
        
        boolean result = skillManager.castSkill(1);
        
        assertThat(result).isTrue();
        // 验证魔力消耗
        verify(owner, atLeastOnce()).restoreMana(-100);
    }
    
    @Test
    @DisplayName("无法释放不存在的技能")
    void testCastNonExistentSkill() {
        boolean result = skillManager.castSkill(999);
        
        assertThat(result).isFalse();
    }
    
    @Test
    @DisplayName("重置所有冷却")
    void testResetAllCooldowns() {
        skillManager.learnSkill(testSkill);
        skillManager.castSkill(1);
        
        skillManager.resetAllCooldowns();
        
        assertThat(skillManager.getSkillCooldown(1)).isEqualTo(0);
    }
    
    @Test
    @DisplayName("重置单个技能冷却")
    void testResetSkillCooldown() {
        skillManager.learnSkill(testSkill);
        skillManager.castSkill(1);
        
        skillManager.resetSkillCooldown(1);
        
        assertThat(skillManager.getSkillCooldown(1)).isEqualTo(0);
    }
    
    @Test
    @DisplayName("获取所有技能")
    void testGetAllSkills() {
        Skill skill2 = new Skill();
        skill2.setSkillId(2);
        skill2.setName("冰冻术");
        
        skillManager.learnSkill(testSkill);
        skillManager.learnSkill(skill2);
        
        Collection<Skill> allSkills = skillManager.getAllSkills();
        
        assertThat(allSkills).hasSize(2);
        assertThat(allSkills).extracting("skillId").containsExactlyInAnyOrder(1, 2);
    }
    
    @Test
    @DisplayName("按类型获取技能")
    void testGetSkillsByType() {
        testSkill.setSkillType(SkillType.OFFENSIVE);
        
        Skill defensiveSkill = new Skill();
        defensiveSkill.setSkillId(2);
        defensiveSkill.setName("护盾");
        defensiveSkill.setSkillType(SkillType.DEFENSIVE);
        
        skillManager.learnSkill(testSkill);
        skillManager.learnSkill(defensiveSkill);
        
        assertThat(skillManager.getSkillsByType(SkillType.OFFENSIVE)).hasSize(1);
        assertThat(skillManager.getSkillsByType(SkillType.DEFENSIVE)).hasSize(1);
    }
    
    @Test
    @DisplayName("获取冷却中的技能")
    void testGetSkillsInCooldown() {
        skillManager.learnSkill(testSkill);
        skillManager.castSkill(1);
        
        assertThat(skillManager.getSkillsInCooldown()).isNotEmpty();
    }
    
    @Test
    @DisplayName("清除所有技能")
    void testClearAllSkills() {
        skillManager.learnSkill(testSkill);
        skillManager.clearAllSkills();
        
        assertThat(skillManager.getSkillCount()).isEqualTo(0);
    }
    
    @Test
    @DisplayName("获取技能摘要")
    void testGetSkillsSummary() {
        skillManager.learnSkill(testSkill);
        
        String summary = skillManager.getSkillsSummary();
        
        assertThat(summary).contains("技能列表");
        assertThat(summary).contains("火球术");
    }
}
