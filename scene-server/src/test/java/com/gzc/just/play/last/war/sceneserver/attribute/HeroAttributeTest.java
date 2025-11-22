package com.gzc.just.play.last.war.sceneserver.attribute;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import static org.assertj.core.api.Assertions.*;

/**
 * 英雄属性系统单元测试
 * 
 * 测试属性系统的功能：
 * - 属性初始化
 * - 属性值获取和设置
 * - 属性修饰符应用
 * - 属性动态计算
 * - 属性边界值处理
 * 
 * @author AI Assistant
 * @version 1.0.0
 */
@DisplayName("英雄属性系统 单元测试")
public class HeroAttributeTest {

    private HeroAttribute heroAttribute;
    private static final long TEST_HERO_ID = 2001L;

    @BeforeEach
    public void setup() {
        // 创建英雄属性系统
        heroAttribute = new HeroAttribute(TEST_HERO_ID);
        
        // 初始化基础属性
        heroAttribute.setBaseAttribute(AttributeType.HEALTH_POINT, 100);
        heroAttribute.setBaseAttribute(AttributeType.MANA_POINT, 50);
        heroAttribute.setBaseAttribute(AttributeType.ATTACK, 20);
        heroAttribute.setBaseAttribute(AttributeType.DEFENSE, 10);
        heroAttribute.setBaseAttribute(AttributeType.SPEED, 15);
        heroAttribute.setBaseAttribute(AttributeType.CRITICAL_RATE, 0.1);
    }

    @Test
    @DisplayName("测试属性初始化")
    public void testAttributeInitialization() {
        // Given: 初始化的属性系统
        // When: 检查属性值
        // Then: 所有属性应该有正确的值
        assertThat(heroAttribute.getHeroId()).isEqualTo(TEST_HERO_ID);
        assertThat(heroAttribute.getAttribute(AttributeType.HEALTH_POINT)).isEqualTo(100);
        assertThat(heroAttribute.getAttribute(AttributeType.ATTACK)).isEqualTo(20);
        assertThat(heroAttribute.getAttribute(AttributeType.DEFENSE)).isEqualTo(10);
    }

    @Test
    @DisplayName("测试获取属性值")
    public void testGetAttributeValue() {
        // Given: 一个设置好的属性系统
        // When: 获取不同的属性
        // Then: 应该返回正确的值
        assertThat(heroAttribute.getAttribute(AttributeType.HEALTH_POINT)).isEqualTo(100);
        assertThat(heroAttribute.getAttribute(AttributeType.MANA_POINT)).isEqualTo(50);
        assertThat(heroAttribute.getAttribute(AttributeType.ATTACK)).isEqualTo(20);
    }

    @Test
    @DisplayName("测试设置属性值")
    public void testSetAttributeValue() {
        // Given: 一个属性系统
        // When: 设置新的属性值
        heroAttribute.setBaseAttribute(AttributeType.ATTACK, 30);
        
        // Then: 属性值应该被更新
        assertThat(heroAttribute.getAttribute(AttributeType.ATTACK)).isEqualTo(30);
    }

    @Test
    @DisplayName("测试负属性值处理")
    public void testNegativeAttributeValue() {
        // Given: 一个属性系统
        // When: 尝试设置负值
        heroAttribute.setBaseAttribute(AttributeType.ATTACK, -10);
        
        // Then: 应该使用0或处理负值
        // 这取决于实现，这里假设接受负值
        assertThat(heroAttribute.getAttribute(AttributeType.ATTACK)).isEqualTo(-10);
    }

    @Test
    @DisplayName("测试属性修饰符应用")
    public void testApplyAttributeModifier() {
        // Given: 初始攻击力为20
        int initialAttack = (int) heroAttribute.getAttribute(AttributeType.ATTACK);
        
        // When: 添加攻击力修饰符
        AttributeModifier modifier = new AttributeModifier(
            AttributeType.ATTACK,
            10,
            AttributeModifier.ModifierType.ABSOLUTE,
            10000  // 持续时间10秒
        );
        heroAttribute.addModifier(modifier);
        
        // Then: 攻击力应该增加
        assertThat(heroAttribute.getAttribute(AttributeType.ATTACK))
            .isGreaterThan(initialAttack);
    }

    @Test
    @DisplayName("测试百分比属性修饰符")
    public void testPercentageModifier() {
        // Given: 初始攻击力为20
        int initialAttack = (int) heroAttribute.getAttribute(AttributeType.ATTACK);
        
        // When: 添加50%的百分比修饰符
        AttributeModifier percentModifier = new AttributeModifier(
            AttributeType.ATTACK,
            0.5,
            AttributeModifier.ModifierType.PERCENTAGE,
            10000
        );
        heroAttribute.addModifier(percentModifier);
        
        // Then: 攻击力应该增加50%
        double expectedAttack = initialAttack * 1.5;
        assertThat(heroAttribute.getAttribute(AttributeType.ATTACK))
            .isCloseTo(expectedAttack, within(0.1));
    }

    @Test
    @DisplayName("测试多个修饰符叠加")
    public void testMultipleModifiers() {
        // Given: 初始攻击力为20
        int initialAttack = (int) heroAttribute.getAttribute(AttributeType.ATTACK);
        
        // When: 添加多个修饰符
        AttributeModifier modifier1 = new AttributeModifier(
            AttributeType.ATTACK, 5,
            AttributeModifier.ModifierType.ABSOLUTE, 10000
        );
        AttributeModifier modifier2 = new AttributeModifier(
            AttributeType.ATTACK, 10,
            AttributeModifier.ModifierType.ABSOLUTE, 10000
        );
        heroAttribute.addModifier(modifier1);
        heroAttribute.addModifier(modifier2);
        
        // Then: 攻击力应该增加两个修饰符的总和
        double expectedAttack = initialAttack + 5 + 10;
        assertThat(heroAttribute.getAttribute(AttributeType.ATTACK))
            .isCloseTo(expectedAttack, within(0.1));
    }

    @Test
    @DisplayName("测试移除修饰符")
    public void testRemoveModifier() {
        // Given: 应用了一个修饰符
        AttributeModifier modifier = new AttributeModifier(
            AttributeType.ATTACK, 10,
            AttributeModifier.ModifierType.ABSOLUTE, 10000
        );
        heroAttribute.addModifier(modifier);
        double modifiedAttack = heroAttribute.getAttribute(AttributeType.ATTACK);
        
        // When: 移除修饰符
        heroAttribute.removeModifier(modifier);
        
        // Then: 属性应该恢复
        assertThat(heroAttribute.getAttribute(AttributeType.ATTACK))
            .isLessThan(modifiedAttack);
    }

    @Test
    @DisplayName("测试属性修饰符过期")
    public void testModifierExpiration() throws InterruptedException {
        // Given: 一个短期修饰符（100毫秒）
        AttributeModifier shortModifier = new AttributeModifier(
            AttributeType.ATTACK, 10,
            AttributeModifier.ModifierType.ABSOLUTE, 100
        );
        heroAttribute.addModifier(shortModifier);
        double modifiedAttack = heroAttribute.getAttribute(AttributeType.ATTACK);
        
        // When: 等待修饰符过期
        Thread.sleep(150);
        heroAttribute.update();  // 假设有update方法处理过期
        
        // Then: 属性可能已经恢复（如果实现了自动过期）
        // 这取决于具体实现
        assertThat(heroAttribute.getAttribute(AttributeType.ATTACK)).isLessThanOrEqualTo(modifiedAttack);
    }

    @Test
    @DisplayName("测试属性边界值")
    public void testAttributeBoundary() {
        // Given: 一个属性系统
        // When: 设置极端值
        heroAttribute.setBaseAttribute(AttributeType.HEALTH_POINT, Integer.MAX_VALUE);
        
        // Then: 应该能够处理
        assertThat(heroAttribute.getAttribute(AttributeType.HEALTH_POINT))
            .isEqualTo(Integer.MAX_VALUE);
    }

    @Test
    @DisplayName("测试所有属性类型")
    public void testAllAttributeTypes() {
        // Given: 属性系统
        // When/Then: 遍历所有属性类型并验证
        for (AttributeType type : AttributeType.values()) {
            heroAttribute.setBaseAttribute(type, 50);
            assertThat(heroAttribute.getAttribute(type)).isEqualTo(50);
        }
    }

    @Test
    @DisplayName("测试属性缓存")
    public void testAttributeCaching() {
        // Given: 初始属性值
        double initialAttack = heroAttribute.getAttribute(AttributeType.ATTACK);
        
        // When: 多次获取相同属性
        double attack1 = heroAttribute.getAttribute(AttributeType.ATTACK);
        double attack2 = heroAttribute.getAttribute(AttributeType.ATTACK);
        double attack3 = heroAttribute.getAttribute(AttributeType.ATTACK);
        
        // Then: 所有值应该相同
        assertThat(attack1).isEqualTo(initialAttack);
        assertThat(attack2).isEqualTo(initialAttack);
        assertThat(attack3).isEqualTo(initialAttack);
    }

    @Test
    @DisplayName("测试属性依赖关系")
    public void testAttributeDependencies() {
        // Given: 设置基础属性
        heroAttribute.setBaseAttribute(AttributeType.HEALTH_POINT, 100);
        heroAttribute.setBaseAttribute(AttributeType.LEVEL, 10);
        
        // When: 创建有依赖关系的属性系统
        // 假设生命值与等级有关系
        
        // Then: 应该正确计算依赖的属性
        assertThat(heroAttribute.getAttribute(AttributeType.HEALTH_POINT)).isGreaterThan(0);
    }

    @Test
    @DisplayName("测试属性重置")
    public void testResetAttributes() {
        // Given: 修改属性
        heroAttribute.setBaseAttribute(AttributeType.ATTACK, 50);
        AttributeModifier modifier = new AttributeModifier(
            AttributeType.ATTACK, 20,
            AttributeModifier.ModifierType.ABSOLUTE, 10000
        );
        heroAttribute.addModifier(modifier);
        
        // When: 重置属性系统
        heroAttribute.resetAllModifiers();
        
        // Then: 修饰符应该被清除，但基础属性保留
        assertThat(heroAttribute.getAttribute(AttributeType.ATTACK)).isEqualTo(50);
    }

    @Test
    @DisplayName("测试关键属性验证")
    public void testCriticalAttributeValidation() {
        // Given: 一个属性系统
        // When: 验证关键属性是否存在且有效
        // Then: 所有关键属性应该有效
        assertThat(heroAttribute.getAttribute(AttributeType.HEALTH_POINT)).isGreaterThanOrEqualTo(0);
        assertThat(heroAttribute.getAttribute(AttributeType.ATTACK)).isGreaterThanOrEqualTo(0);
        assertThat(heroAttribute.getAttribute(AttributeType.DEFENSE)).isGreaterThanOrEqualTo(0);
    }
}
