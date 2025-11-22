package com.gzc.just.play.last.war.sceneserver.effect;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * StatusEffectManager 效果管理器测试
 * 
 * 测试状态效果的应用、移除、堆叠、修饰符等功能
 * 
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-11-22
 */
@DisplayName("StatusEffectManager 状态效果管理系统测试")
@ExtendWith(MockitoExtension.class)
class StatusEffectManagerTest {
    
    @Mock
    private GameUnit owner;
    
    private StatusEffectManager effectManager;
    private StatusEffect testEffect;
    
    @BeforeEach
    void setUp() {
        when(owner.getObjectId()).thenReturn(1L);
        effectManager = new StatusEffectManager(owner);
        
        testEffect = new StatusEffect();
        testEffect.setStatusType(StatusType.STUN);
        testEffect.setDuration(5000);
        testEffect.setId("effect_1");
    }
    
    @Test
    @DisplayName("应用效果")
    void testApplyEffect() {
        effectManager.applyEffect(testEffect);
        
        assertThat(effectManager.getEffectCount()).isEqualTo(1);
        assertThat(effectManager.hasEffect(StatusType.STUN)).isTrue();
    }
    
    @Test
    @DisplayName("应用空效果不起作用")
    void testApplyNullEffect() {
        effectManager.applyEffect(null);
        
        assertThat(effectManager.getEffectCount()).isEqualTo(0);
    }
    
    @Test
    @DisplayName("移除效果")
    void testRemoveEffect() {
        effectManager.applyEffect(testEffect);
        effectManager.removeEffect("effect_1");
        
        assertThat(effectManager.getEffectCount()).isEqualTo(0);
        assertThat(effectManager.hasEffect(StatusType.STUN)).isFalse();
    }
    
    @Test
    @DisplayName("按类型移除所有效果")
    void testRemoveEffectByType() {
        effectManager.applyEffect(testEffect);
        effectManager.removeEffectByType(StatusType.STUN);
        
        assertThat(effectManager.getEffectCount()).isEqualTo(0);
    }
    
    @Test
    @DisplayName("刷新效果")
    void testRefreshEffect() {
        StatusEffect mockEffect = mock(StatusEffect.class);
        when(mockEffect.getStatusType()).thenReturn(StatusType.STUN);
        when(mockEffect.getId()).thenReturn("effect_1");
        when(mockEffect.isActive()).thenReturn(true);
        
        effectManager.applyEffect(mockEffect);
        effectManager.refreshEffect(StatusType.STUN);
        
        verify(mockEffect).onRefresh();
    }
    
    @Test
    @DisplayName("清除所有效果")
    void testClearAllEffects() {
        StatusEffect effect2 = new StatusEffect();
        effect2.setStatusType(StatusType.SLOW);
        effect2.setId("effect_2");
        
        effectManager.applyEffect(testEffect);
        effectManager.applyEffect(effect2);
        
        effectManager.clearAllEffects();
        
        assertThat(effectManager.getEffectCount()).isEqualTo(0);
    }
    
    @Test
    @DisplayName("检查是否受到控制")
    void testIsControlled() {
        StatusEffect controlEffect = new StatusEffect();
        controlEffect.setStatusType(StatusType.STUN);
        controlEffect.setId("effect_control");
        
        effectManager.applyEffect(controlEffect);
        
        assertThat(effectManager.isControlled()).isTrue();
    }
    
    @Test
    @DisplayName("检查是否被沉默")
    void testIsSilenced() {
        StatusEffect silenceEffect = new StatusEffect();
        silenceEffect.setStatusType(StatusType.SILENCE);
        silenceEffect.setId("effect_silence");
        
        effectManager.applyEffect(silenceEffect);
        
        assertThat(effectManager.isSilenced()).isTrue();
    }
    
    @Test
    @DisplayName("检查是否被冻结")
    void testIsFrozen() {
        StatusEffect freezeEffect = new StatusEffect();
        freezeEffect.setStatusType(StatusType.FREEZE);
        freezeEffect.setId("effect_freeze");
        
        effectManager.applyEffect(freezeEffect);
        
        assertThat(effectManager.isFrozen()).isTrue();
    }
    
    @Test
    @DisplayName("检查是否被眩晕")
    void testIsStunned() {
        effectManager.applyEffect(testEffect);
        
        assertThat(effectManager.isStunned()).isTrue();
    }
    
    @Test
    @DisplayName("检查是否无敌")
    void testIsInvulnerable() {
        StatusEffect invEffect = new StatusEffect();
        invEffect.setStatusType(StatusType.INVULNERABLE);
        invEffect.setId("effect_inv");
        
        effectManager.applyEffect(invEffect);
        
        assertThat(effectManager.isInvulnerable()).isTrue();
    }
    
    @Test
    @DisplayName("获取移动速度修正")
    void testGetSpeedModifier() {
        // 默认没有效果
        assertThat(effectManager.getSpeedModifier()).isEqualTo(1.0);
        
        // 冻结效果：无法移动
        StatusEffect freezeEffect = new StatusEffect();
        freezeEffect.setStatusType(StatusType.FREEZE);
        freezeEffect.setId("effect_freeze");
        
        effectManager.applyEffect(freezeEffect);
        assertThat(effectManager.getSpeedModifier()).isEqualTo(0);
    }
    
    @Test
    @DisplayName("获取伤害修正")
    void testGetDamageModifier() {
        // 默认没有效果
        assertThat(effectManager.getDamageModifier()).isEqualTo(1.0);
        
        // 力量效果：伤害增加50%
        StatusEffect powerEffect = new StatusEffect();
        powerEffect.setStatusType(StatusType.POWER);
        powerEffect.setId("effect_power");
        
        effectManager.applyEffect(powerEffect);
        assertThat(effectManager.getDamageModifier()).isEqualTo(1.5);
    }
    
    @Test
    @DisplayName("获取防御修正")
    void testGetDefenseModifier() {
        // 默认没有效果
        assertThat(effectManager.getDefenseModifier()).isEqualTo(1.0);
        
        // 护盾效果：防御增加50%
        StatusEffect shieldEffect = new StatusEffect();
        shieldEffect.setStatusType(StatusType.SHIELD);
        shieldEffect.setId("effect_shield");
        
        effectManager.applyEffect(shieldEffect);
        assertThat(effectManager.getDefenseModifier()).isEqualTo(1.5);
    }
    
    @Test
    @DisplayName("获取活跃效果列表")
    void testGetActiveEffects() {
        StatusEffect effect2 = new StatusEffect();
        effect2.setStatusType(StatusType.SLOW);
        effect2.setId("effect_2");
        
        effectManager.applyEffect(testEffect);
        effectManager.applyEffect(effect2);
        
        assertThat(effectManager.getActiveEffects()).hasSize(2);
    }
    
    @Test
    @DisplayName("获取按类型分类的效果")
    void testGetEffectsByType() {
        effectManager.applyEffect(testEffect);
        
        assertThat(effectManager.getEffectsByType(StatusType.STUN)).hasSize(1);
        assertThat(effectManager.getEffectsByType(StatusType.SLOW)).isEmpty();
    }
}
