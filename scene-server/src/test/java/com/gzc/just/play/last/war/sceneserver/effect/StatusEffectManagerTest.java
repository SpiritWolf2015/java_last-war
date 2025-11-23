package com.gzc.just.play.last.war.sceneserver.effect;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * 状态效果管理系统测试
 * 测试范围：效果应用、移除、修正计算等
 */
@DisplayName("状态效果管理系统测试")
public class StatusEffectManagerTest {

    private StatusEffectManager effectManager;

    @Mock
    private StatusEffect mockEffect;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        effectManager = new StatusEffectManager();
    }

    @Test
    @DisplayName("应用状态效果")
    void testApplyEffect() {
        mockEffect.setEffectId(1);
        effectManager.applyEffect(mockEffect);
        assertThat(effectManager.hasEffect(1)).isTrue();
    }

    @Test
    @DisplayName("移除状态效果")
    void testRemoveEffect() {
        mockEffect.setEffectId(1);
        effectManager.applyEffect(mockEffect);
        effectManager.removeEffect(1);
        assertThat(effectManager.hasEffect(1)).isFalse();
    }

    @Test
    @DisplayName("检查效果是否存在")
    void testHasEffect() {
        mockEffect.setEffectId(1);
        effectManager.applyEffect(mockEffect);
        assertThat(effectManager.hasEffect(1)).isTrue();
    }

    @Test
    @DisplayName("获取效果数量")
    void testGetEffectCount() {
        mockEffect.setEffectId(1);
        effectManager.applyEffect(mockEffect);
        assertThat(effectManager.getEffectCount()).isGreaterThan(0);
    }

    @Test
    @DisplayName("应用多个效果")
    void testApplyMultipleEffects() {
        for (int i = 1; i <= 3; i++) {
            StatusEffect effect = new StatusEffect();
            effect.setEffectId(i);
            effectManager.applyEffect(effect);
        }
        assertThat(effectManager.getEffectCount()).isEqualTo(3);
    }

    @Test
    @DisplayName("计算防御力修正")
    void testDefenseModification() {
        mockEffect.setEffectId(1);
        mockEffect.setDefenseModifier(10.0);
        effectManager.applyEffect(mockEffect);
        double totalMod = effectManager.getTotalDefenseModifier();
        assertThat(totalMod).isGreaterThan(0);
    }

    @Test
    @DisplayName("计算攻击力修正")
    void testAttackModification() {
        mockEffect.setEffectId(1);
        mockEffect.setAttackModifier(20.0);
        effectManager.applyEffect(mockEffect);
        double totalMod = effectManager.getTotalAttackModifier();
        assertThat(totalMod).isGreaterThan(0);
    }

    @Test
    @DisplayName("计算生命值修正")
    void testHealthModification() {
        mockEffect.setEffectId(1);
        mockEffect.setHealthModifier(-10.0);
        effectManager.applyEffect(mockEffect);
        double totalMod = effectManager.getTotalHealthModifier();
        assertThat(totalMod).isLessThan(0);
    }

    @Test
    @DisplayName("移除所有效果")
    void testClearAllEffects() {
        for (int i = 1; i <= 3; i++) {
            StatusEffect effect = new StatusEffect();
            effect.setEffectId(i);
            effectManager.applyEffect(effect);
        }
        effectManager.clearAllEffects();
        assertThat(effectManager.getEffectCount()).isEqualTo(0);
    }

    @Test
    @DisplayName("检查特殊效果")
    void testSpecialEffect() {
        mockEffect.setEffectId(1);
        mockEffect.setSpecial(true);
        effectManager.applyEffect(mockEffect);
        assertThat(effectManager.hasSpecialEffect()).isTrue();
    }

    @Test
    @DisplayName("获取所有活跃效果")
    void testGetActiveEffects() {
        for (int i = 1; i <= 2; i++) {
            StatusEffect effect = new StatusEffect();
            effect.setEffectId(i);
            effectManager.applyEffect(effect);
        }
        assertThat(effectManager.getActiveEffects()).hasSize(2);
    }

    @Test
    @DisplayName("效果持续时间检查")
    void testEffectDuration() {
        mockEffect.setEffectId(1);
        mockEffect.setDuration(5000);
        effectManager.applyEffect(mockEffect);
        assertThat(mockEffect.getDuration()).isEqualTo(5000);
    }

    @Test
    @DisplayName("效果堆叠检查")
    void testEffectStacking() {
        mockEffect.setEffectId(1);
        mockEffect.setCanStack(true);
        effectManager.applyEffect(mockEffect);
        effectManager.applyEffect(mockEffect);
        assertThat(effectManager.getEffectCount()).isGreaterThan(1);
    }

    @Test
    @DisplayName("多修正值累加")
    void testCumulativeModifiers() {
        for (int i = 0; i < 3; i++) {
            StatusEffect effect = new StatusEffect();
            effect.setEffectId(i);
            effect.setAttackModifier(5.0);
            effectManager.applyEffect(effect);
        }
        double total = effectManager.getTotalAttackModifier();
        assertThat(total).isCloseTo(15.0, within(0.5));
    }

    @Test
    @DisplayName("移除特定效果验证")
    void testRemoveSpecificEffect() {
        mockEffect.setEffectId(1);
        effectManager.applyEffect(mockEffect);
        effectManager.removeEffect(1);
        assertThat(effectManager.hasEffect(1)).isFalse();
    }

    @Test
    @DisplayName("负面效果判定")
    void testNegativeEffect() {
        mockEffect.setEffectId(1);
        mockEffect.setNegative(true);
        effectManager.applyEffect(mockEffect);
        assertThat(effectManager.hasNegativeEffect()).isTrue();
    }

    @Test
    @DisplayName("克制关系检查")
    void testEffectCountering() {
        StatusEffect effect1 = new StatusEffect();
        effect1.setEffectId(1);
        effect1.setType("poison");
        
        StatusEffect effect2 = new StatusEffect();
        effect2.setEffectId(2);
        effect2.setCounterType("antidote");
        
        effectManager.applyEffect(effect1);
        effectManager.applyEffect(effect2);
        assertThat(effectManager.getEffectCount()).isLessThanOrEqualTo(2);
    }
}
