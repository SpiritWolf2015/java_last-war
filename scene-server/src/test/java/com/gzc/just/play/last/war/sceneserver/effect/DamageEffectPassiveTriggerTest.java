package com.gzc.just.play.last.war.sceneserver.effect;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleComponent;
import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectChainFacade;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.system.AttributeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillStateService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.config.EffectCategory;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectDamageType;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.config.TargetType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveConfigServices;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTargetType;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType;
import com.gzc.just.play.last.war.sceneserver.process.DamageService;
import com.gzc.just.play.last.war.sceneserver.process.PassiveSkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessDamageResultQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameUnitQueryDao;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillType;

@DisplayName("DamageEffect：伤害/护盾/被动触发点对齐测试")
class DamageEffectPassiveTriggerTest {

    @AfterEach
    void cleanup() {
        // 被动配置随 session 生命周期（进程级单例由容器注入），测试间无需清理全局实例
    }

    private static PassiveSkillConfig passive(int id, PassiveSkillTriggerType trigger, int effectId) {
        PassiveSkillConfig ps = new PassiveSkillConfig();
        ps.setPassiveSkillId(id);
        PassiveConfigServices.SKILL.addTriggerType(ps, trigger);
        PassiveConfigServices.SKILL.setTargetType(ps, PassiveSkillTargetType.SELF);
        PassiveConfigServices.SKILL.setTriggerNextEffectIds(ps, List.of(effectId));
        return ps;
    }

    private static EffectConfig directPhysicalDamage(int effectId, float baseDamage) {
        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(effectId);
        cfg.setEffectName("dmg-" + effectId);
        cfg.setEffectType(EffectType.DAMAGE);
        cfg.setEffectCategory(EffectCategory.DIRECT);
        cfg.setDamageType(EffectDamageType.PHYSICAL);
        cfg.setBaseValue(baseDamage);
        cfg.setCanCrit(false);
        cfg.setCanDodge(false);
        cfg.setTargetType(TargetType.ENEMY);
        return cfg;
    }

    @Test
    @DisplayName("护盾全吸收：触发普攻结算前/后与Attacked，但不触发Hurted；未吸收时Hurted触发")
    void shieldAbsorbShouldNotTriggerHurtedButOtherTriggersShouldWork() {
        // attacker：普攻计算 before/after（计算前后各一次）
        BattleComponent component =
            BattleSessions.createComponent(21L, "damage-passive-test", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        List<Integer> triggeredEffectIds = new CopyOnWriteArrayList<>();
        BattleEffectChainFacade facadeSpy = spy(session.getEffectChainFacade());
        doAnswer(invocation -> {
            triggeredEffectIds.addAll(invocation.getArgument(0));
            return null;
        }).when(facadeSpy).addEffectsFromCfg(any(), any(), any(), anyLong(),
            any(), any(), any(), any());
        ((BattleEffectChainAccessImpl) session.getCapabilityBundle().getEffectChain())
            .bindEffectChainFacade(facadeSpy);
        PassiveSkillConfigManager cfgMgr = session.getCapabilityBundle().getPassiveSkillConfig();
        cfgMgr.register(passive(3001, PassiveSkillTriggerType.NORMAL_ATTACK_CALCULATE_BEFORE, 91001));
        cfgMgr.register(passive(3002, PassiveSkillTriggerType.NORMAL_ATTACK_CALCULATE_AFTER, 91002));

        // defender：被攻击（attacked）+ 受伤（hurted）
        cfgMgr.register(passive(3003, PassiveSkillTriggerType.ATTACKED, 91003));
        cfgMgr.register(passive(3004, PassiveSkillTriggerType.HURTED, 91004));

        Hero attacker = new Hero(210001L, 1L, 1, "A", "A", GameObjectCamp.CAMP_1, 1000, 100,
            session.getCapabilityBundle());
        Hero defender = new Hero(210002L, 2L, 1, "B", "B", GameObjectCamp.CAMP_2, 1000, 100,
            session.getCapabilityBundle());
        session.getCapabilityBundle().registerUnit(attacker);
        session.getCapabilityBundle().registerUnit(defender);

        session.getPassiveSkillManager().addPassiveSkill(attacker, 3001, 1000);
        session.getPassiveSkillManager().addPassiveSkill(attacker, 3002, 1000);
        session.getPassiveSkillManager().addPassiveSkill(defender, 3003, 1000);
        session.getPassiveSkillManager().addPassiveSkill(defender, 3004, 1000);

        Skill normalAttack = mock(Skill.class);
        when(normalAttack.getSkillType()).thenReturn(SkillType.NORMAL_ATTACK);

        // 1) 护盾全吸收
        // 注意：护盾内部用 System.currentTimeMillis() 判定过期，因此这里也传真实时间；duration<=0 表示“直到被打破”。
        QuerySupport.unitQuery().getCombatAccess(defender).applyShield(defender, 999999, System.currentTimeMillis(),
            0, true);

        EffectConfig dmgCfg = directPhysicalDamage(92001, 100);
                DamageEffect dmg = new DamageEffect(dmgCfg, attacker, Collections.singletonList(defender),
            1000, QuerySupport.access(), new DamageService(new ProcessDamageResultQueryDao(),
                new ProcessGameUnitQueryDao(), new GameUnitQueryService(new SkillStateService(),
                    new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                        BattleValueFactoryServices.DAO),
                        new BattleMathService(BattleValueFactoryServices.DAO), BattleValueFactoryServices.DAO),
                    new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                        new CampRelationService(new ProcessGameObjectCampQueryDao()),
                        new BattleMathService(BattleValueFactoryServices.DAO), new BattleUnitImpactService(),
                            BattleValueFactoryServices.DAO),
                    new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)));
                dmg.bindAccessFallback(QuerySupport.access());
        dmg.setSourceSkill(normalAttack);

        session.addEffect(dmg, 1000);
        session.getEffectManager().tick(1000, 0);

        Set<Integer> got = Set.copyOf(new ArrayList<>(triggeredEffectIds));
        assertTrue(got.containsAll(Set.of(91001, 91002, 91003)));
        assertFalse(got.contains(91004));

        // 2) 取消护盾，实际扣血：Hurted 应触发
        triggeredEffectIds.clear();
        QuerySupport.unitQuery().getCombatAccess(defender).clearShield(defender);

                DamageEffect dmg2 = new DamageEffect(dmgCfg, attacker, Collections.singletonList(defender),
            2000, QuerySupport.access(), new DamageService(new ProcessDamageResultQueryDao(),
                new ProcessGameUnitQueryDao(), new GameUnitQueryService(new SkillStateService(),
                    new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                        BattleValueFactoryServices.DAO),
                        new BattleMathService(BattleValueFactoryServices.DAO), BattleValueFactoryServices.DAO),
                    new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                        new CampRelationService(new ProcessGameObjectCampQueryDao()),
                        new BattleMathService(BattleValueFactoryServices.DAO), new BattleUnitImpactService(),
                            BattleValueFactoryServices.DAO),
                    new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)));
                dmg2.bindAccessFallback(QuerySupport.access());
        dmg2.setSourceSkill(normalAttack);
        session.addEffect(dmg2, 2000);
        session.getEffectManager().tick(2000, 0);

        Set<Integer> got2 = Set.copyOf(new ArrayList<>(triggeredEffectIds));
        assertTrue(got2.containsAll(Set.of(91001, 91002, 91003, 91004)));

        session.getCapabilityBundle().unregisterUnit(attacker.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(defender.getObjectId(), "end");
    }

    @Test
    @DisplayName("普通伤害链路：ATTACKED 仅触发一次（去重）")
    void normalAttackDamagedShouldTriggerAttackedOnlyOnce() {
        BattleComponent component =
            BattleSessions.createComponent(22L, "normal-attacked-once", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        List<Integer> triggeredEffectIds = new CopyOnWriteArrayList<>();
        BattleEffectChainFacade facadeSpy = spy(session.getEffectChainFacade());
        doAnswer(invocation -> {
            triggeredEffectIds.addAll(invocation.getArgument(0));
            return null;
        }).when(facadeSpy).addEffectsFromCfg(any(), any(), any(), anyLong(),
            any(), any(), any(), any());
        ((BattleEffectChainAccessImpl) session.getCapabilityBundle().getEffectChain())
            .bindEffectChainFacade(facadeSpy);
        session.getCapabilityBundle().getPassiveSkillConfig().register(passive(3101, PassiveSkillTriggerType.ATTACKED,
            91101));

        Hero attacker = new Hero(220001L, 1L, 1, "A", "A", GameObjectCamp.CAMP_1, 1000, 100,
            session.getCapabilityBundle());
        Hero defender = new Hero(220002L, 2L, 1, "B", "B", GameObjectCamp.CAMP_2, 1000, 100,
            session.getCapabilityBundle());
        session.getCapabilityBundle().registerUnit(attacker);
        session.getCapabilityBundle().registerUnit(defender);
        session.getPassiveSkillManager().addPassiveSkill(defender, 3101, 1000);

        Skill normalAttack = mock(Skill.class);
        when(normalAttack.getSkillType()).thenReturn(SkillType.NORMAL_ATTACK);

        EffectConfig dmgCfg = directPhysicalDamage(92011, 100);
                DamageEffect dmg = new DamageEffect(dmgCfg, attacker, Collections.singletonList(defender),
            1000, QuerySupport.access(), new DamageService(new ProcessDamageResultQueryDao(),
                new ProcessGameUnitQueryDao(), new GameUnitQueryService(new SkillStateService(),
                    new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                        BattleValueFactoryServices.DAO),
                        new BattleMathService(BattleValueFactoryServices.DAO), BattleValueFactoryServices.DAO),
                    new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                        new CampRelationService(new ProcessGameObjectCampQueryDao()),
                        new BattleMathService(BattleValueFactoryServices.DAO), new BattleUnitImpactService(),
                            BattleValueFactoryServices.DAO),
                    new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)));
                dmg.bindAccessFallback(QuerySupport.access());
        dmg.setSourceSkill(normalAttack);

        session.addEffect(dmg, 1000);
        session.getEffectManager().tick(1000, 0);

        int cnt = Collections.frequency(triggeredEffectIds, 91101);
        org.junit.jupiter.api.Assertions.assertEquals(1, cnt);

        session.getCapabilityBundle().unregisterUnit(attacker.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(defender.getObjectId(), "end");
    }

    @Test
    @DisplayName("技能伤害链路：SKILL_ATTACK 仅触发一次（去重）")
    void skillDamageShouldTriggerSkillAttackOnlyOnce() {
        BattleComponent component =
            BattleSessions.createComponent(23L, "skill-attack-once", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        List<Integer> triggeredEffectIds = new CopyOnWriteArrayList<>();
        BattleEffectChainFacade facadeSpy = spy(session.getEffectChainFacade());
        doAnswer(invocation -> {
            triggeredEffectIds.addAll(invocation.getArgument(0));
            return null;
        }).when(facadeSpy).addEffectsFromCfg(any(), any(), any(), anyLong(),
            any(), any(), any(), any());
        ((BattleEffectChainAccessImpl) session.getCapabilityBundle().getEffectChain())
            .bindEffectChainFacade(facadeSpy);
        session.getCapabilityBundle().getPassiveSkillConfig().register(passive(3201,
            PassiveSkillTriggerType.SKILL_ATTACK, 91201));

        Hero attacker = new Hero(230001L, 1L, 1, "A", "A", GameObjectCamp.CAMP_1, 1000, 100,
            session.getCapabilityBundle());
        Hero defender = new Hero(230002L, 2L, 1, "B", "B", GameObjectCamp.CAMP_2, 1000, 100,
            session.getCapabilityBundle());
        session.getCapabilityBundle().registerUnit(attacker);
        session.getCapabilityBundle().registerUnit(defender);
        session.getPassiveSkillManager().addPassiveSkill(attacker, 3201, 1000);

        Skill skill = mock(Skill.class);
        when(skill.getSkillType()).thenReturn(SkillType.SINGLE_TARGET);

        EffectConfig dmgCfg = directPhysicalDamage(92021, 100);
                DamageEffect dmg = new DamageEffect(dmgCfg, attacker, Collections.singletonList(defender),
            1000, QuerySupport.access(), new DamageService(new ProcessDamageResultQueryDao(),
                new ProcessGameUnitQueryDao(), new GameUnitQueryService(new SkillStateService(),
                    new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                        BattleValueFactoryServices.DAO),
                        new BattleMathService(BattleValueFactoryServices.DAO), BattleValueFactoryServices.DAO),
                    new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)),
                        new CampRelationService(new ProcessGameObjectCampQueryDao()),
                        new BattleMathService(BattleValueFactoryServices.DAO), new BattleUnitImpactService(),
                            BattleValueFactoryServices.DAO),
                    new AttributeService(new BattleMathService(BattleValueFactoryServices.DAO)));
                dmg.bindAccessFallback(QuerySupport.access());
        dmg.setSourceSkill(skill);

        session.addEffect(dmg, 1000);
        session.getEffectManager().tick(1000, 0);

        int cnt = Collections.frequency(triggeredEffectIds, 91201);
        org.junit.jupiter.api.Assertions.assertEquals(1, cnt);

        session.getCapabilityBundle().unregisterUnit(attacker.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(defender.getObjectId(), "end");
    }
}
