package com.gzc.just.play.last.war.sceneserver.skill;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Collections;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.buff.BuffManagerAccess;
import com.gzc.just.play.last.war.sceneserver.config.BuffType;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.config.TargetType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.UnitCapabilityProviderAccess;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;

/** 增益效果在 standalone（未走装配期绑定）下的访问回退兜底回归。 */
@DisplayName("增益效果 standalone 访问回退兜底")
class BuffManagerFallbackTest {

    private static class TestUnit extends GameUnit {
        TestUnit(long objectId, BattleCapabilityBundle session) {
            super(objectId, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 1000, 0, 0, 0, session);
        }
    }

    private static EffectConfig buffConfig(int effectId) {
        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(effectId);
        cfg.setEffectName("test-buff-" + effectId);
        cfg.setEffectType(EffectType.BUFF);
        cfg.setBuffType(BuffType.ATTACK_BOOST);
        cfg.setBaseValue(1);
        cfg.setDuration(10_000);
        cfg.setDispellable(true);
        cfg.setTargetType(TargetType.ALL);
        return cfg;
    }

    @Test
    @DisplayName("未绑定 D 且单位无战斗上下文时返回 null，不抛 NPE")
    void unboundFactoryReturnsNullWithoutSession() {
        SkillEffectFactory factory = new SkillEffectFactory();
        assertNull(factory.buffManagerFor(new TestUnit(1, null)));
        assertNull(factory.buffManagerFor(null));
    }

    @Test
    @DisplayName("未绑定 D 时按访问回退服务的等价语义回落到战斗上下文的能力域提供者")
    void unboundFactoryFallsBackToSessionCapabilityProvider() {
        UnitCapabilityProviderAccess provider = QuerySupport.provider();
        BattleCapabilityBundle session = mock(BattleCapabilityBundle.class);
        when(session.capabilityProvider()).thenReturn(provider);
        TestUnit unit = new TestUnit(2, session);

        SkillEffectFactory factory = new SkillEffectFactory();
        BuffManagerAccess manager = factory.buffManagerFor(unit);
        assertNotNull(manager);
        assertSame(provider.getBuffManager(unit), manager);
    }

    @Test
    @DisplayName("绑定 D 后与访问回退服务的读法一致")
    void boundFactoryUsesAccessFallback() {
        UnitCapabilityProviderAccess provider = QuerySupport.provider();
        BattleCapabilityBundle session = mock(BattleCapabilityBundle.class);
        when(session.capabilityProvider()).thenReturn(provider);
        TestUnit unit = new TestUnit(3, session);

        SkillEffectFactory factory = new SkillEffectFactory();
        factory.bindAccessFallback(QuerySupport.access());
        assertSame(QuerySupport.access().getBuffManager(unit), factory.buffManagerFor(unit));
    }

    @Test
    @DisplayName("BuffSkillEffect 在未绑定 D 时 begin 不抛 NPE 且能经兜底挂载 Buff")
    void buffSkillEffectBeginFallsBackToSession() {
        UnitCapabilityProviderAccess provider = QuerySupport.provider();
        BattleCapabilityBundle session = mock(BattleCapabilityBundle.class);
        when(session.capabilityProvider()).thenReturn(provider);
        when(session.getSightSystem()).thenReturn(mock(SightSystem.class));
        TestUnit caster = new TestUnit(4, session);
        TestUnit target = new TestUnit(5, session);
        SkillEffectFactory factory = new SkillEffectFactory();

        BuffSkillEffect effect =
            new BuffSkillEffect(factory, buffConfig(95101), caster, Collections.singletonList(target), 1_000L);
        assertDoesNotThrow(effect::begin);
        assertEquals(1, provider.getBuffManager(target).getTotalBuffCount());
    }

    @Test
    @DisplayName("未绑定 D 且目标无战斗上下文时两个效果 begin 均不抛 NPE")
    void effectsBeginWithoutSessionDoNotThrow() {
        SkillEffectFactory factory = new SkillEffectFactory();
        TestUnit caster = new TestUnit(6, null);
        TestUnit target = new TestUnit(7, null);
        EffectConfig cfg = buffConfig(95102);

        assertDoesNotThrow(() -> new BuffSkillEffect(factory, cfg, caster,
            Collections.singletonList(target), 1_000L).begin());
        assertDoesNotThrow(() -> new PurifySkillEffect(factory, cfg, caster,
            Collections.singletonList(target), 1_000L).begin());
    }
}
