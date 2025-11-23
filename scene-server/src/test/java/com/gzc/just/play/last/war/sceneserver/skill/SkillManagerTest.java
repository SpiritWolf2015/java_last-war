package com.gzc.just.play.last.war.sceneserver.skill;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * 技能系统测试
 * 测试范围：技能学习、升级、释放、冷却等
 */
@DisplayName("技能管理系统测试")
public class SkillManagerTest {

    private SkillManager skillManager;

    @Mock
    private Skill mockSkill;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        skillManager = new SkillManager();
    }

    @Test
    @DisplayName("学习技能")
    void testLearnSkill() {
        mockSkill.setSkillId(1);
        skillManager.learnSkill(mockSkill);
        assertThat(skillManager.getSkillCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("学习重复技能")
    void testLearnDuplicateSkill() {
        mockSkill.setSkillId(1);
        skillManager.learnSkill(mockSkill);
        skillManager.learnSkill(mockSkill);
        assertThat(skillManager.getSkillCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("技能升级")
    void testUpgradeSkill() {
        mockSkill.setSkillId(1);
        mockSkill.setLevel(1);
        skillManager.learnSkill(mockSkill);
        skillManager.upgradeSkill(1);
        assertThat(mockSkill.getLevel()).isGreaterThan(1);
    }

    @Test
    @DisplayName("升级不存在的技能")
    void testUpgradeNonExistentSkill() {
        assertThatThrownBy(() -> skillManager.upgradeSkill(999))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("查询技能")
    void testQuerySkill() {
        mockSkill.setSkillId(1);
        skillManager.learnSkill(mockSkill);
        Skill found = skillManager.getSkill(1);
        assertThat(found).isNotNull();
    }

    @Test
    @DisplayName("遗忘技能")
    void testForgetSkill() {
        mockSkill.setSkillId(1);
        skillManager.learnSkill(mockSkill);
        skillManager.forgetSkill(1);
        assertThat(skillManager.getSkillCount()).isEqualTo(0);
    }

    @Test
    @DisplayName("检查技能可用性")
    void testCanCastSkill() {
        mockSkill.setSkillId(1);
        mockSkill.setCooldownRemaining(0);
        skillManager.learnSkill(mockSkill);
        boolean canCast = skillManager.canCastSkill(1);
        assertThat(canCast).isTrue();
    }

    @Test
    @DisplayName("技能冷却中不可用")
    void testCantCastSkillInCooldown() {
        mockSkill.setSkillId(1);
        mockSkill.setCooldownRemaining(1000);
        skillManager.learnSkill(mockSkill);
        boolean canCast = skillManager.canCastSkill(1);
        assertThat(canCast).isFalse();
    }

    @Test
    @DisplayName("获取所有技能")
    void testGetAllSkills() {
        mockSkill.setSkillId(1);
        skillManager.learnSkill(mockSkill);
        assertThat(skillManager.getAllSkills()).hasSize(1);
    }

    @Test
    @DisplayName("更新技能冷却")
    void testUpdateCooldown() {
        mockSkill.setSkillId(1);
        mockSkill.setCooldownRemaining(100);
        skillManager.learnSkill(mockSkill);
        skillManager.updateCooldown(50);
        assertThat(mockSkill.getCooldownRemaining()).isLessThan(100);
    }

    @Test
    @DisplayName("技能学习后默认不在冷却")
    void testNewSkillNotInCooldown() {
        mockSkill.setSkillId(1);
        mockSkill.setCooldownRemaining(0);
        skillManager.learnSkill(mockSkill);
        assertThat(skillManager.canCastSkill(1)).isTrue();
    }

    @Test
    @DisplayName("遗忘不存在的技能")
    void testForgetNonExistentSkill() {
        assertThatThrownBy(() -> skillManager.forgetSkill(999))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("技能名称获取")
    void testGetSkillName() {
        mockSkill.setSkillId(1);
        mockSkill.setName("火球术");
        skillManager.learnSkill(mockSkill);
        String name = skillManager.getSkillName(1);
        assertThat(name).isEqualTo("火球术");
    }

    @Test
    @DisplayName("技能数量限制")
    void testSkillCountLimit() {
        for (int i = 1; i <= 10; i++) {
            Skill skill = new Skill();
            skill.setSkillId(i);
            skillManager.learnSkill(skill);
        }
        assertThat(skillManager.getSkillCount()).isLessThanOrEqualTo(10);
    }
}
