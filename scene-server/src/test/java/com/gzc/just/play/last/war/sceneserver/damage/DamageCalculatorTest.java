package com.gzc.just.play.last.war.sceneserver.damage;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import static org.assertj.core.api.Assertions.*;

/**
 * 伤害计算器单元测试
 * 
 * 测试伤害计算的各个方面：
 * - 基础伤害计算
 * - 躲避判定
 * - 防御力计算
 * - 暴击判定
 * - 最终伤害输出
 * 
 * @author AI Assistant
 * @version 1.0.0
 */
@DisplayName("伤害计算器 单元测试")
public class DamageCalculatorTest {

    private TestGameUnit attacker;
    private TestGameUnit defender;

    @BeforeEach
    public void setup() {
        // 创建攻击者
        attacker = new TestGameUnit(
            1001L,
            GameObjectType.UNIT_HERO,
            GameObjectCamp.CAMP_PLAYER,
            100, 50, 20.0, 5.0, 10.0
        );
        attacker.initialize();

        // 创建防守者
        defender = new TestGameUnit(
            1002L,
            GameObjectType.UNIT_HERO,
            GameObjectCamp.CAMP_ENEMY,
            100, 50, 15.0, 8.0, 8.0
        );
        defender.initialize();
    }

    @Test
    @DisplayName("测试基础伤害计算")
    public void testBaseDamageCalculation() {
        // Given: 攻击者和防守者
        int baseDamage = 50;
        
        // When: 计算物理伤害
        DamageResult result = DamageCalculator.calculateDamage(
            attacker, defender, baseDamage, DamageType.PHYSICAL
        );

        // Then: 伤害结果不为空且有效
        assertThat(result).isNotNull();
        assertThat(result.getBaseDamage()).isEqualTo(baseDamage);
        assertThat(result.getFinalDamage()).isGreaterThan(0);
        assertThat(result.getAttackerId()).isEqualTo(1001L);
        assertThat(result.getDefenderId()).isEqualTo(1002L);
    }

    @Test
    @DisplayName("测试零伤害处理")
    public void testZeroDamage() {
        // Given: 零伤害
        int baseDamage = 0;
        
        // When: 计算伤害
        DamageResult result = DamageCalculator.calculateDamage(
            attacker, defender, baseDamage, DamageType.PHYSICAL
        );

        // Then: 最终伤害应该是0
        assertThat(result.getFinalDamage()).isEqualTo(0);
    }

    @Test
    @DisplayName("测试负伤害处理")
    public void testNegativeDamage() {
        // Given: 负伤害
        int baseDamage = -20;
        
        // When: 计算伤害
        DamageResult result = DamageCalculator.calculateDamage(
            attacker, defender, baseDamage, DamageType.PHYSICAL
        );

        // Then: 最终伤害应该是0
        assertThat(result.getFinalDamage()).isEqualTo(0);
    }

    @Test
    @DisplayName("测试防御力减伤")
    public void testDefenseReduction() {
        // Given: 基础伤害和防守者有防御力
        int baseDamage = 50;
        double defenseValue = defender.getDefense();  // 8.0

        // When: 计算伤害
        DamageResult result = DamageCalculator.calculateDamage(
            attacker, defender, baseDamage, DamageType.PHYSICAL
        );

        // Then: 防御力应该减少伤害
        assertThat(result.getDamageAfterDefense()).isLessThan(result.getDamageAfterBonus());
    }

    @Test
    @DisplayName("测试魔法伤害")
    public void testMagicalDamage() {
        // Given: 魔法伤害
        int baseDamage = 40;
        
        // When: 计算魔法伤害
        DamageResult result = DamageCalculator.calculateDamage(
            attacker, defender, baseDamage, DamageType.MAGICAL
        );

        // Then: 伤害应该生效
        assertThat(result.getFinalDamage()).isGreaterThan(0);
        assertThat(result.getDamageType()).isEqualTo(DamageType.MAGICAL);
    }

    @Test
    @DisplayName("测试真实伤害（不受防御影响）")
    public void testTrueDamage() {
        // Given: 真实伤害
        int baseDamage = 30;
        
        // When: 计算真实伤害
        DamageResult result = DamageCalculator.calculateTrueDamage(attacker, defender, baseDamage);

        // Then: 伤害应该等于基础伤害
        assertThat(result.getFinalDamage()).isEqualTo(baseDamage);
        assertThat(result.getDamageType()).isEqualTo(DamageType.TRUE_DAMAGE);
    }

    @Test
    @DisplayName("测试暴击判定")
    public void testCriticalStrikeProbability() {
        // Given: 攻击者有暴击率
        attacker.setCriticalRate(0.5);  // 50%暴击率
        int baseDamage = 50;
        
        // When: 多次计算伤害来验证暴击概率
        int criticalCount = 0;
        int trials = 100;
        
        for (int i = 0; i < trials; i++) {
            DamageResult result = DamageCalculator.calculateDamage(
                attacker, defender, baseDamage, DamageType.PHYSICAL
            );
            if (result.isCritical()) {
                criticalCount++;
            }
        }

        // Then: 暴击次数应该接近50%
        double criticalRate = (double) criticalCount / trials;
        assertThat(criticalRate).isBetween(0.2, 0.8);  // 宽松范围（概率测试可能波动）
    }

    @Test
    @DisplayName("测试暴击伤害倍数")
    public void testCriticalMultiplier() {
        // Given: 100%暴击率的攻击者
        attacker.setCriticalRate(1.0);  // 100%暴击率
        int baseDamage = 50;
        
        // When: 计算伤害
        DamageResult result = DamageCalculator.calculateDamage(
            attacker, defender, baseDamage, DamageType.PHYSICAL
        );

        // Then: 应该是暴击，伤害应该被放大
        assertThat(result.isCritical()).isTrue();
        assertThat(result.getCriticalMultiplier()).isNotNull();
        assertThat(result.getFinalDamage()).isGreaterThan(baseDamage);
    }

    @Test
    @DisplayName("测试普通攻击伤害")
    public void testNormalAttackDamage() {
        // Given: 一个攻击者和防守者
        
        // When: 计算普通攻击伤害
        DamageResult result = DamageCalculator.calculateNormalAttackDamage(attacker, defender);

        // Then: 伤害应该基于攻击力
        assertThat(result.getFinalDamage()).isGreaterThan(0);
        assertThat(result.getDamageReason()).contains("普通攻击");
    }

    @Test
    @DisplayName("测试技能伤害计算")
    public void testSkillDamage() {
        // Given: 技能伤害倍率为1.5
        float skillDamageRate = 1.5f;
        int skillId = 101;
        
        // When: 计算技能伤害
        DamageResult result = DamageCalculator.calculateSkillDamage(
            attacker, defender, skillId, skillDamageRate
        );

        // Then: 伤害应该基于攻击力和倍率
        assertThat(result.getFinalDamage()).isGreaterThan(0);
        assertThat(result.getDamageReason()).contains("技能");
    }

    @Test
    @DisplayName("测试治疗计算")
    public void testHealingCalculation() {
        // Given: 一个治疗者和目标
        int healAmount = 50;
        
        // When: 计算治疗
        DamageResult result = DamageCalculator.calculateHealing(attacker, defender, healAmount);

        // Then: 伤害应该是负数（表示治疗）
        assertThat(result.getBaseDamage()).isEqualTo(-healAmount);
        assertThat(result.getFinalDamage()).isLessThanOrEqualTo(0);
        assertThat(result.getDamageType()).isEqualTo(DamageType.HEAL);
    }

    @Test
    @DisplayName("测试伤害结果中的时间戳")
    public void testDamageResultTimestamp() {
        // Given: 进行伤害计算
        long beforeTime = System.currentTimeMillis();
        DamageResult result = DamageCalculator.calculateDamage(
            attacker, defender, 50, DamageType.PHYSICAL
        );
        long afterTime = System.currentTimeMillis();

        // Then: 时间戳应该在计算过程中
        assertThat(result.getTimestamp()).isBetween(beforeTime, afterTime);
    }

    @Test
    @DisplayName("测试纯伤害类型")
    public void testPureDamageType() {
        // Given: 纯伤害类型
        int baseDamage = 40;
        
        // When: 计算纯伤害
        DamageResult result = DamageCalculator.calculateDamage(
            attacker, defender, baseDamage, DamageType.PURE
        );

        // Then: 伤害应该生效
        assertThat(result.getDamageType()).isEqualTo(DamageType.PURE);
        assertThat(result.getFinalDamage()).isGreaterThan(0);
    }

    @Test
    @DisplayName("测试最小伤害限制")
    public void testMinimumDamageLimit() {
        // Given: 防守者有很高的防御力
        TestGameUnit strongDefender = new TestGameUnit(
            1003L,
            GameObjectType.UNIT_NPC,
            GameObjectCamp.CAMP_ENEMY,
            200, 100, 10.0, 200.0, 5.0  // 防御力200
        );
        strongDefender.initialize();

        // When: 计算伤害
        DamageResult result = DamageCalculator.calculateDamage(
            attacker, strongDefender, 20, DamageType.PHYSICAL
        );

        // Then: 伤害应该至少是1
        assertThat(result.getFinalDamage()).isGreaterThanOrEqualTo(1);
    }

    @Test
    @DisplayName("测试相同类型伤害的一致性")
    public void testSameDamageTypeConsistency() {
        // Given: 两次相同的伤害计算
        DamageResult result1 = DamageCalculator.calculateDamage(
            attacker, defender, 100, DamageType.PHYSICAL
        );
        
        DamageResult result2 = DamageCalculator.calculateDamage(
            attacker, defender, 100, DamageType.PHYSICAL
        );

        // Then: 基础伤害应该相同
        assertThat(result1.getBaseDamage()).isEqualTo(result2.getBaseDamage());
        assertThat(result1.getDamageType()).isEqualTo(result2.getDamageType());
    }

    /**
     * 测试用的GameUnit实现类
     */
    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
                          int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

        @Override
        protected void checkDeadState() {
            // 实现检查死亡状态的逻辑
        }
    }
}
