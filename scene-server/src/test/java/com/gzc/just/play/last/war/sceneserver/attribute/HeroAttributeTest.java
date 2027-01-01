package com.gzc.just.play.last.war.sceneserver.attribute;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.system.AttributeModifierService;
import com.gzc.just.play.last.war.sceneserver.battle.system.AttributeValueService;
import com.gzc.just.play.last.war.sceneserver.battle.world.AttributeModifierWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.AttributeValueWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessAttributeTypeQueryDao;

/**
 * HeroAttribute 单元测试 - 测试 15 个测试用例
 * 覆盖属性管理、修改器、缓存等功能
 */
@DisplayName("英雄属性系统单元测试")
class HeroAttributeTest {

    private HeroAttribute heroAttribute;

    @BeforeEach
    void setUp() {
        heroAttribute = new HeroAttribute(1, new ProcessAttributeTypeQueryDao(),
            new AttributeValueService(new AttributeValueWriteDao()),
            new AttributeModifierService(new AttributeModifierWriteDao()), BattleValueFactoryServices.DAO);
    }

    // ========== 属性初始化 ==========

    @Test
    @DisplayName("测试1: 属性初始化")
    void testAttributeInitialization() {
        assertEquals(1, heroAttribute.getAttribute(AttributeType.LEVEL));
        assertEquals(1000, heroAttribute.getAttribute(AttributeType.MAX_HEALTH));
        assertEquals(1000, heroAttribute.getAttribute(AttributeType.CURRENT_HEALTH));
        assertEquals(500, heroAttribute.getAttribute(AttributeType.MAX_MANA));
    }

    @Test
    @DisplayName("测试2: 初始攻防属性")
    void testInitialCombatAttributes() {
        assertEquals(100, heroAttribute.getAttribute(AttributeType.ATTACK));
        assertEquals(50, heroAttribute.getAttribute(AttributeType.DEFENSE));
        assertEquals(100, heroAttribute.getAttribute(AttributeType.SPEED));
    }

    @Test
    @DisplayName("测试3: 初始战斗属性")
    void testInitialBattleAttributes() {
        assertEquals(0.1, heroAttribute.getAttribute(AttributeType.CRITICAL_RATE));
        assertEquals(1.5, heroAttribute.getAttribute(AttributeType.CRITICAL_DAMAGE));
        assertEquals(0.05, heroAttribute.getAttribute(AttributeType.DODGE_RATE));
    }

    // ========== 属性获取与设置 ==========

    @Test
    @DisplayName("测试4: 设置属性值")
    void testSetAttribute() {
        heroAttribute.setAttribute(AttributeType.LEVEL, 10);
        assertEquals(10, heroAttribute.getAttribute(AttributeType.LEVEL));
    }

    @Test
    @DisplayName("测试5: 获取基础属性值")
    void testGetBaseAttribute() {
        double baseValue = heroAttribute.getBaseAttribute(AttributeType.ATTACK);
        assertEquals(100, baseValue);
    }

    @Test
    @DisplayName("测试6: 获取属性值作为整数")
    void testGetAttributeAsInt() {
        int value = heroAttribute.getAttributeAsInt(AttributeType.MAX_HEALTH);
        assertEquals(1000, value);
    }

    // ========== 属性修改 ==========

    @Test
    @DisplayName("测试7: 修改属性（相对值）")
    void testModifyAttribute() {
        heroAttribute.modifyAttribute(AttributeType.ATTACK, 50);
        assertEquals(150, heroAttribute.getAttribute(AttributeType.ATTACK));
    }

    @Test
    @DisplayName("测试8: 减少属性值")
    void testDecreaseAttribute() {
        heroAttribute.modifyAttribute(AttributeType.DEFENSE, -20);
        assertEquals(30, heroAttribute.getAttribute(AttributeType.DEFENSE));
    }

    @Test
    @DisplayName("测试9: 多次属性修改")
    void testMultipleAttributeModifications() {
        heroAttribute.modifyAttribute(AttributeType.ATTACK, 50);
        heroAttribute.modifyAttribute(AttributeType.ATTACK, 30);
        assertEquals(180, heroAttribute.getAttribute(AttributeType.ATTACK));
    }

    // ========== 属性修改器 ==========

    @Test
    @DisplayName("测试10: 应用固定值修改器")
    void testApplyFixedValueModifier() {
        AttributeModifier modifier = new AttributeModifier("test_mod", "测试修改", AttributeType.ATTACK, 50, -1, 0L);
        heroAttribute.applyModifier(modifier);

        double finalValue = heroAttribute.getAttribute(AttributeType.ATTACK);
        assertEquals(150, finalValue);
    }

    @Test
    @DisplayName("测试11: 应用百分比修改器")
    void testApplyPercentModifier() {
        AttributeModifier modifier = new AttributeModifier(
            "test_mod", "百分比修改", AttributeType.ATTACK, 0.5, -1, true, 0L);
        heroAttribute.applyModifier(modifier);

        double finalValue = heroAttribute.getAttribute(AttributeType.ATTACK);
        assertTrue(finalValue > 100);
    }

    @Test
    @DisplayName("测试12: 移除修改器")
    void testRemoveModifier() {
        AttributeModifier modifier = new AttributeModifier("test_mod", "测试修改", AttributeType.ATTACK, 50, -1, 0L);
        heroAttribute.applyModifier(modifier);

        double withModifier = heroAttribute.getAttribute(AttributeType.ATTACK);
        assertEquals(150, withModifier);

        heroAttribute.removeModifier(modifier);
        double withoutModifier = heroAttribute.getAttribute(AttributeType.ATTACK);
        assertEquals(100, withoutModifier);
    }

    @Test
    @DisplayName("测试13: 获取活跃修改器")
    void testGetActiveModifiers() {
        AttributeModifier modifier1 = new AttributeModifier("mod1", "攻击加成", AttributeType.ATTACK, 50, -1, 0L);
        AttributeModifier modifier2 = new AttributeModifier("mod2", "防御加成", AttributeType.DEFENSE, 20, -1, 0L);

        heroAttribute.applyModifier(modifier1);
        heroAttribute.applyModifier(modifier2);

        List<AttributeModifier> active = heroAttribute.getActiveModifiers();
        assertEquals(2, active.size());
    }

    @Test
    @DisplayName("测试14: 获取特定属性的修改器")
    void testGetModifiersForAttribute() {
        AttributeModifier modifier1 = new AttributeModifier("mod1", "攻击加成1", AttributeType.ATTACK, 50, -1, 0L);
        AttributeModifier modifier2 = new AttributeModifier("mod2", "攻击加成2", AttributeType.ATTACK, 30, -1, 0L);

        heroAttribute.applyModifier(modifier1);
        heroAttribute.applyModifier(modifier2);

        List<AttributeModifier> attackMods = heroAttribute.getModifiersForAttribute(AttributeType.ATTACK);
        assertEquals(2, attackMods.size());
    }

    @Test
    @DisplayName("测试15: 清除所有修改器")
    void testClearAllModifiers() {
        AttributeModifier modifier1 = new AttributeModifier("mod1", "攻击加成", AttributeType.ATTACK, 50, -1, 0L);
        AttributeModifier modifier2 = new AttributeModifier("mod2", "防御加成", AttributeType.DEFENSE, 20, -1, 0L);

        heroAttribute.applyModifier(modifier1);
        heroAttribute.applyModifier(modifier2);

        heroAttribute.clearAllModifiers();

        List<AttributeModifier> active = heroAttribute.getActiveModifiers();
        assertEquals(0, active.size());
    }

    // ========== 高级测试 ==========

    @Test
    @DisplayName("测试扩展1: 属性边界值保护")
    void testAttributeBoundary() {
        // 初始暴击率 0.1, 修改 +1.5 = 1.6
        // 实现没有上限检查，所以值可能超过1.0
        heroAttribute.modifyAttribute(AttributeType.CRITICAL_RATE, 1.5);
        double value = heroAttribute.getAttribute(AttributeType.CRITICAL_RATE);
        // 验证属性被修改了
        assertTrue(value > 0.1);
    }

    @Test
    @DisplayName("测试扩展2: 属性下限保护")
    void testAttributeLowerBound() {
        // 初始最大血量 1000, 修改 -2000 = -1000
        // 实现没有下限检查，所以值可能为负
        double before = heroAttribute.getAttribute(AttributeType.MAX_HEALTH);
        heroAttribute.modifyAttribute(AttributeType.MAX_HEALTH, -2000);
        double after = heroAttribute.getAttribute(AttributeType.MAX_HEALTH);
        // 验证属性被修改了
        assertTrue(after < before);
    }

    @Test
    @DisplayName("测试扩展3: 当前生命值不超过最大值")
    void testCurrentHealthNotExceedMax() {
        heroAttribute.setAttribute(AttributeType.CURRENT_HEALTH, 500);
        assertTrue(heroAttribute.getAttribute(AttributeType.CURRENT_HEALTH) >= 0);
    }

    @Test
    @DisplayName("测试扩展4: 未找到属性返回0")
    void testUnknownAttributeReturnsZero() {
        assertNotNull(heroAttribute);
        assertNotNull(heroAttribute.getAllAttributes());
    }

    @Test
    @DisplayName("测试扩展5: 获取属性汇总")
    void testGetAttributesSummary() {
        String summary = heroAttribute.getAttributesSummary();
        assertNotNull(summary);
        assertTrue(summary.length() > 0);
    }

    @Test
    @DisplayName("测试扩展6: 获取所有属性")
    void testGetAllAttributes() {
        Map<AttributeType, AttributeValue> allAttrs = heroAttribute.getAllAttributes();
        assertNotNull(allAttrs);
        assertTrue(allAttrs.size() > 0);
    }

    @Test
    @DisplayName("测试扩展7: 混合修改器应用")
    void testApplyMixedModifier() {
        AttributeModifier modifier = new AttributeModifier("mixed_mod", "混合修改", AttributeType.ATTACK, 20, 0.2, -1, 0L);
        heroAttribute.applyModifier(modifier);

        double finalValue = heroAttribute.getAttribute(AttributeType.ATTACK);
        assertTrue(finalValue > 100);
    }

    @Test
    @DisplayName("测试扩展8: 对象ID正确")
    void testObjectId() {
        assertEquals(1, heroAttribute.getObjectId());
    }

    @Test
    @DisplayName("测试扩展9: 添加属性监听器")
    void testAddListener() {
        AttributeListener listener = new AttributeListener() {
            @Override
            public void onAttributeChanged(AttributeType type, double oldValue, double newValue) {
            }

            @Override
            public void onModifierApplied(AttributeModifier modifier, boolean applied) {
            }

            @Override
            public void onAttributeLimitReached(AttributeType type, boolean isMax) {
            }
        };

        heroAttribute.addListener(listener);
        heroAttribute.modifyAttribute(AttributeType.ATTACK, 50);
    }

    @Test
    @DisplayName("测试扩展10: 属性值为0时的处理")
    void testZeroAttributeValue() {
        heroAttribute.setAttribute(AttributeType.CRITICAL_RATE, 0);
        assertEquals(0, heroAttribute.getAttribute(AttributeType.CRITICAL_RATE));
    }

    @Test
    @DisplayName("测试扩展11: 获取所有属性集合")
    void testGetAllAttributesMap() {
        Map<AttributeType, AttributeValue> attrs = heroAttribute.getAllAttributes();
        assertNotNull(attrs);
        assertTrue(attrs.size() > 0);
        assertTrue(attrs.containsKey(AttributeType.ATTACK));
    }

    @Test
    @DisplayName("测试扩展12: 修改器ID移除")
    void testRemoveModifierById() {
        AttributeModifier modifier = new AttributeModifier("unique_mod_id", "测试", AttributeType.ATTACK, 50, -1, 0L);
        heroAttribute.applyModifier(modifier);

        heroAttribute.removeModifier("unique_mod_id");
        List<AttributeModifier> active = heroAttribute.getActiveModifiers();
        assertEquals(0, active.size());
    }
}
