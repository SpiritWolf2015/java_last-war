package com.gzc.just.play.last.war.sceneserver.battle.effect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyInt;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleComponent;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCommandAccessImpl;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.config.NextEffectCfg;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;

@DisplayName("BattleEffectChainService 拆分回归测试")
class BattleEffectChainServiceTest {

    private static final class Recording {
        private final BattleSession session;

        private final List<SkillEffect> recordedEffects = new ArrayList<>();

        private final List<Integer> recordedDelayOverrides = new ArrayList<>();

        private Recording(long battleId, String battleName) {
            BattleComponent component =
                BattleSessions.createComponent(battleId, battleName, SceneBattleType.MATCH);
            session = component.battleSession();
            // 命令入口已改为后置 bind，效果录制 SHALL 经 spy 注入实际承载者。
            BattleEffectManager spy = spy(session.getEffectManager());
            doAnswer(invocation -> {
                SkillEffect effect = invocation.getArgument(0);
                if (effect != null) {
                    recordedEffects.add(effect);
                    recordedDelayOverrides.add(invocation.getArgument(2));
                }
                return null;
            }).when(spy).addEffect(any(), anyLong(), anyInt());
            ((BattleCommandAccessImpl) session.getCapabilityBundle().getCommandAccess())
                .bindEffectManager(spy);
        }
    }

    @Test
    @DisplayName("addEffectsFromCfg：召唤物 caster 应重映射到父英雄，并保留链路上下文")
    void addEffectsFromCfg_shouldRemapCasterAndPreserveChainContext() {
        Recording rec = new Recording(98001L, "effect-chain-cfg");
        BattleSession session = rec.session;

        GameUnit hero = mockUnit(98011L, true, 0L);
        when(hero.getPosX()).thenReturn((double) (101));
        when(hero.getPosY()).thenReturn((double) (0));
        when(hero.getPosZ()).thenReturn((double) (202));
        when(hero.getDirectionX()).thenReturn((float) (0));
        when(hero.getDirectionY()).thenReturn((float) (0));
        when(hero.getDirectionZ()).thenReturn((float) (1));

        GameUnit summon = mockUnit(98012L, false, hero.getObjectId());
        when(summon.getPosX()).thenReturn((double) (7));
        when(summon.getPosY()).thenReturn((double) (0));
        when(summon.getPosZ()).thenReturn((double) (8));
        when(summon.getDirectionX()).thenReturn((float) (1));
        when(summon.getDirectionY()).thenReturn((float) (0));
        when(summon.getDirectionZ()).thenReturn((float) (0));

        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(summon);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(98021);
        cfg.setEffectType(EffectType.HEAL);
        cfg.setEffectName("effect-chain-heal");
        cfg.setTriggerChance(1.0f);
        cfg.setBaseValue(1);
        session.getCapabilityBundle().getSkillConfig().registerEffectConfig(cfg);

        Position chainPos = new Position(11, 0, 22);
        Vector3 chainDir = new Vector3(3, 0, 4);
        Skill sourceSkill = mock(Skill.class);

        try {
            session.addEffectsFromCfg(
                List.of(98021),
                summon,
                Collections.singletonList(hero),
                1000L,
                summon,
                sourceSkill,
                chainPos,
                chainDir);

            assertEquals(1, rec.recordedEffects.size());
            SkillEffect effect = rec.recordedEffects.get(0);
            assertSame(hero, effect.getCaster());
            assertSame(summon, effect.getStartSkillUnit());
            assertSame(sourceSkill, effect.getSourceSkill());
            assertNotNull(effect.getChainPos());
            assertEquals(11D, effect.getChainPos().getX(), 0.0001D);
            assertEquals(22D, effect.getChainPos().getZ(), 0.0001D);
            assertNotNull(effect.getChainDir());
            assertEquals(0.6D, effect.getChainDir().getX(), 0.0001D);
            assertEquals(0.8D, effect.getChainDir().getZ(), 0.0001D);
            assertEquals(List.of(-1), rec.recordedDelayOverrides);
        } finally {
            session.getCapabilityBundle().unregisterUnit(summon.getObjectId(), "test-end");
            session.getCapabilityBundle().unregisterUnit(hero.getObjectId(), "test-end");
        }
    }

    @Test
    @DisplayName("addEffectsFromNextCfgs：应透传 delay，并按最近 owner 挂接 depended 效果")
    void addEffectsFromNextCfgs_shouldPreserveDelayAndDependencyOrder() throws Exception {
        Recording rec = new Recording(98002L, "effect-chain-next");
        BattleSession session = rec.session;

        GameUnit caster = mockUnit(98031L, true, 0L);
        when(caster.getPosX()).thenReturn((double) (0));
        when(caster.getPosY()).thenReturn((double) (0));
        when(caster.getPosZ()).thenReturn((double) (0));
        when(caster.getDirectionX()).thenReturn((float) (0));
        when(caster.getDirectionY()).thenReturn((float) (0));
        when(caster.getDirectionZ()).thenReturn((float) (1));
        session.getCapabilityBundle().registerUnit(caster);

        EffectConfig ownerCfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        ownerCfg.setEffectId(98041);
        ownerCfg.setEffectType(EffectType.HEAL);
        ownerCfg.setEffectName("next-owner");
        ownerCfg.setTriggerChance(1.0f);
        ownerCfg.setBaseValue(1);
        session.getCapabilityBundle().getSkillConfig().registerEffectConfig(ownerCfg);

        EffectConfig dependentCfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        dependentCfg.setEffectId(98042);
        dependentCfg.setEffectType(EffectType.HEAL);
        dependentCfg.setEffectName("next-dependent");
        dependentCfg.setTriggerChance(1.0f);
        dependentCfg.setBaseValue(1);
        session.getCapabilityBundle().getSkillConfig().registerEffectConfig(dependentCfg);

        List<NextEffectCfg> nextCfgs = List.of(
            new NextEffectCfg(98041, 120, List.of(98042)),
            new NextEffectCfg(98042, 230, List.of()));

        try {
            session.addEffectsFromNextCfgs(nextCfgs, caster, Collections.singletonList(caster), 2000L, caster, null);

            assertEquals(2, rec.recordedEffects.size());
            assertEquals(List.of(120, 230), rec.recordedDelayOverrides);

            Field dependentEffectsField = SkillEffect.class.getDeclaredField("dependentEffects");
            dependentEffectsField.setAccessible(true);
            @SuppressWarnings("unchecked")
            List<SkillEffect> dependentEffects =
                (List<SkillEffect>) dependentEffectsField.get(rec.recordedEffects.get(0));
            assertEquals(1, dependentEffects.size());
            assertSame(rec.recordedEffects.get(1), dependentEffects.get(0));
        } finally {
            session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "test-end");
        }
    }

    private static GameUnit mockUnit(long objGuid, boolean hero, long masterGuid) {
        GameUnit unit = mock(GameUnit.class);
        when(unit.getObjectId()).thenReturn(objGuid);
        when(unit.getMasterGuid()).thenReturn(masterGuid);
        when(unit.getObjectType()).thenReturn(hero ? GameObjectType.HERO : GameObjectType.NPC);
        when(unit.isDead()).thenReturn(false);
        when(unit.isDestroyed()).thenReturn(false);
        when(unit.isActive()).thenReturn(true);

        return unit;
    }
}
