package com.gzc.just.play.last.war.sceneserver.effect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyInt;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleComponent;
import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectChainFacade;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGatewayHandle;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGatewayImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.config.NextEffectCfg;
import com.gzc.just.play.last.war.sceneserver.config.RangeShapeType;
import com.gzc.just.play.last.war.sceneserver.config.TargetType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveConfigServices;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTargetType;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;

@DisplayName("RangeEffect最小闭环测试")
class RangeEffectTest {

    // 注：被动配置改为进程级单例（Spring bean）后随 session 走，测试间不需要清理全局实例

    private static final class Recording {
        final BattleSession session;

        final List<Long> triggeredTargets = new CopyOnWriteArrayList<>();

        final List<Long> triggeredTargetsByStructuredNext = new CopyOnWriteArrayList<>();

        final List<Integer> triggeredEffectIds = new CopyOnWriteArrayList<>();

        final List<Integer> rangeModelEmits = new CopyOnWriteArrayList<>();

        final List<Integer> rangeModelEnds = new CopyOnWriteArrayList<>();

        private Recording(long battleId, String battleName) {
            BattleComponent component =
                BattleSessions.createComponent(battleId, battleName, SceneBattleType.MATCH);
            session = component.battleSession();
            BattleEffectChainFacade facadeSpy = spy(session.getEffectChainFacade());
            doAnswer(invocation -> {
                triggeredEffectIds.addAll(invocation.getArgument(0));
                List<GameUnit> targets = invocation.getArgument(2);
                if (targets != null) {
                    for (GameUnit t : targets) {
                        if (t != null) {
                            triggeredTargets.add(t.getObjectId());
                        }
                    }
                }
                return null;
            }).when(facadeSpy).addEffectsFromCfg(any(), any(), any(), anyLong(),
                any(), any(), any(), any());
            doAnswer(invocation -> {
                List<GameUnit> targets = invocation.getArgument(2);
                if (targets != null) {
                    for (GameUnit t : targets) {
                        if (t != null) {
                            triggeredTargetsByStructuredNext.add(t.getObjectId());
                        }
                    }
                }
                return null;
            }).when(facadeSpy).addEffectsFromNextCfgs(any(), any(), any(), anyLong(),
                any(), any(), any(), any());
            ((BattleEffectChainAccessImpl) session.getCapabilityBundle().getEffectChain())
                .bindEffectChainFacade(facadeSpy);
            BattleNotifyGatewayImpl notifySpy = spy(session.getNotifyGateway());
            doAnswer(invocation -> {
                rangeModelEmits.add(invocation.getArgument(2));
                return null;
            }).when(notifySpy).notifySkillModelRange(anyLong(), anyInt(), anyInt(), any(), any());
            doAnswer(invocation -> {
                rangeModelEnds.add(invocation.getArgument(1));
                return null;
            }).when(notifySpy).notifySkillModelRangeEnd(anyLong(), anyInt(), any());
            ((BattleNotifyGatewayHandle) session.getCapabilityBundle().getNotifyGateway())
                .bindNotifyGateway(notifySpy);
        }
    }

    private static void markEnemies(GameUnit caster, GameUnit target) {
        when(caster.getCamp()).thenReturn(GameObjectCamp.CAMP_1);
        when(target.getCamp()).thenReturn(GameObjectCamp.CAMP_2);
    }

    @Test
    @DisplayName("interval扫描：范围内目标触发intervalNextEffectIds")
    void intervalScanTriggersTargetsInRange() {
        Recording rec = new Recording(2L, "range-test");
        BattleSession session = rec.session;

        GameUnit caster = mock(GameUnit.class);
        when(caster.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(caster.getObjectId()).thenReturn(20001L);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);

        when(caster.getPosX()).thenReturn((double) (0));
        when(caster.getPosY()).thenReturn((double) (0));
        when(caster.getPosZ()).thenReturn((double) (0));

        GameUnit inRange = mock(GameUnit.class);
        when(inRange.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(inRange.getObjectId()).thenReturn(20002L);
        when(inRange.isDead()).thenReturn(false);
        when(inRange.getPosX()).thenReturn((double) (3));
        when(inRange.getPosY()).thenReturn((double) (0));
        when(inRange.getPosZ()).thenReturn((double) (4)); // dist=5

        GameUnit outRange = mock(GameUnit.class);
        when(outRange.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(outRange.getObjectId()).thenReturn(20003L);
        when(outRange.isDead()).thenReturn(false);
        when(outRange.getPosX()).thenReturn((double) (10));
        when(outRange.getPosY()).thenReturn((double) (0));
        when(outRange.getPosZ()).thenReturn((double) (0));

        markEnemies(caster, inRange);
        markEnemies(caster, outRange);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(inRange);
        session.getCapabilityBundle().registerUnit(outRange);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(91001);
        cfg.setEffectType(EffectType.RANGE);
        cfg.setTargetType(TargetType.ENEMY);
        cfg.setRange(6);
        cfg.setDuration(2000);
        cfg.setIntervalTime(1000);
        cfg.setRangeTimes(2);
        cfg.setIntervalNextEffectIds(List.of(90001));

        RangeEffect range = new RangeEffect(cfg, caster, Collections.emptyList(), 1000,
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO), new BattleMathService(BattleValueFactoryServices.DAO));
        range.bindAccessFallback(QuerySupport.access());
        session.addEffect(range, 1000);

        // begin 会触发一次 interval
        assertEquals(List.of(20002L), rec.triggeredTargets);

        // 下一次 interval（2000）再触发一次
        session.getEffectManager().tick(2000, 1000);
        assertEquals(List.of(20002L, 20002L), rec.triggeredTargets);

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(inRange.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(outRange.getObjectId(), "end");
    }

    @Test
    @DisplayName("rangeTimes：限制 interval 触发次数（对齐 C++ n32RangeTimes）")
    void rangeTimesLimitsIntervalTriggers() {
        Recording rec = new Recording(3L, "range-times");
        BattleSession session = rec.session;

        GameUnit caster = mock(GameUnit.class);
        when(caster.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(caster.getObjectId()).thenReturn(30001L);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);

        when(caster.getPosX()).thenReturn((double) (0));
        when(caster.getPosY()).thenReturn((double) (0));
        when(caster.getPosZ()).thenReturn((double) (0));

        GameUnit inRange = mock(GameUnit.class);
        when(inRange.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(inRange.getObjectId()).thenReturn(30002L);
        when(inRange.isDead()).thenReturn(false);
        when(inRange.getPosX()).thenReturn((double) (3));
        when(inRange.getPosY()).thenReturn((double) (0));
        when(inRange.getPosZ()).thenReturn((double) (4)); // dist=5

        markEnemies(caster, inRange);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(inRange);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(91002);
        cfg.setEffectType(EffectType.RANGE);
        cfg.setTargetType(TargetType.ENEMY);
        cfg.setRange(6);
        cfg.setDuration(5000);
        cfg.setIntervalTime(1000);
        cfg.setRangeTimes(1);
        cfg.setIntervalNextEffectIds(List.of(90001));

        RangeEffect range = new RangeEffect(cfg, caster, Collections.emptyList(), 1000,
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO), new BattleMathService(BattleValueFactoryServices.DAO));
        range.bindAccessFallback(QuerySupport.access());
        session.addEffect(range, 1000);

        // begin 触发 1 次
        assertEquals(List.of(30002L), rec.triggeredTargets);

        // 再推进多个 interval：由于 rangeTimes=1，不应再触发
        session.getEffectManager().tick(2000, 1000);
        session.getEffectManager().tick(3000, 1000);
        assertEquals(List.of(30002L), rec.triggeredTargets);

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(inRange.getObjectId(), "end");
    }

    @Test
    @DisplayName("bIfHasEffect=false：不下行 RangeEffect/RangeEffectEnd，但仍可触发效果链")
    void rangeHasEffectFalseSkipsDownlinkButKeepsLogic() {
        Recording rec = new Recording(4L, "range-has-effect");
        BattleSession session = rec.session;

        GameUnit caster = mock(GameUnit.class);
        when(caster.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(caster.getObjectId()).thenReturn(40001L);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);

        when(caster.getPosX()).thenReturn((double) (0));
        when(caster.getPosY()).thenReturn((double) (0));
        when(caster.getPosZ()).thenReturn((double) (0));

        GameUnit inRange = mock(GameUnit.class);
        when(inRange.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(inRange.getObjectId()).thenReturn(40002L);
        when(inRange.isDead()).thenReturn(false);
        when(inRange.getPosX()).thenReturn((double) (1));
        when(inRange.getPosY()).thenReturn((double) (0));
        when(inRange.getPosZ()).thenReturn((double) (0));

        markEnemies(caster, inRange);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(inRange);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(91003);
        cfg.setEffectType(EffectType.RANGE);
        cfg.setTargetType(TargetType.ENEMY);
        cfg.setRange(6);
        cfg.setDuration(2000);
        cfg.setIntervalTime(1000);
        cfg.setRangeTimes(1);
        cfg.setRangeHasEffect(false);
        cfg.setIntervalNextEffectIds(List.of(90001));

        RangeEffect range = new RangeEffect(cfg, caster, Collections.emptyList(), 1000,
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO), new BattleMathService(BattleValueFactoryServices.DAO));
        range.bindAccessFallback(QuerySupport.access());
        session.addEffect(range, 1000);

        // 逻辑仍然生效（能触发链）
        assertEquals(List.of(40002L), rec.triggeredTargets);

        // 但不应产生表现下行
        assertEquals(List.of(), rec.rangeModelEmits);

        // 结束也不应下行
        session.getEffectManager().tick(3000, 2000);
        assertEquals(List.of(), rec.rangeModelEnds);

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(inRange.getObjectId(), "end");
    }

    @Test
    @DisplayName("rangeTimes=0：不触发 interval 命中链（对齐 C++ n32RangeTimes 语义）")
    void rangeTimesZeroShouldNotTrigger() {
        Recording rec = new Recording(5L, "range-times-zero");
        BattleSession session = rec.session;

        GameUnit caster = mock(GameUnit.class);
        when(caster.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(caster.getObjectId()).thenReturn(50001L);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);

        when(caster.getPosX()).thenReturn((double) (0));
        when(caster.getPosY()).thenReturn((double) (0));
        when(caster.getPosZ()).thenReturn((double) (0));

        GameUnit inRange = mock(GameUnit.class);
        when(inRange.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(inRange.getObjectId()).thenReturn(50002L);
        when(inRange.isDead()).thenReturn(false);
        when(inRange.getPosX()).thenReturn((double) (1));
        when(inRange.getPosY()).thenReturn((double) (0));
        when(inRange.getPosZ()).thenReturn((double) (0));
        markEnemies(caster, inRange);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(inRange);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(91004);
        cfg.setEffectType(EffectType.RANGE);
        cfg.setTargetType(TargetType.ENEMY);
        cfg.setRange(6);
        cfg.setDuration(2000);
        cfg.setIntervalTime(500);
        cfg.setRangeTimes(0);
        cfg.setIntervalNextEffectIds(List.of(90001));

        RangeEffect range = new RangeEffect(cfg, caster, Collections.emptyList(), 1000,
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO), new BattleMathService(BattleValueFactoryServices.DAO));
        range.bindAccessFallback(QuerySupport.access());
        session.addEffect(range, 1000);

        session.getEffectManager().tick(1500, 500);
        session.getEffectManager().tick(2000, 500);

        assertEquals(List.of(), rec.triggeredTargets);

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(inRange.getObjectId(), "end");
    }

    @Test
    @DisplayName("intervalNextEffects：优先走结构化链路（addEffectsFromNextCfgs）")
    void intervalStructuredNextShouldBePreferred() {
        Recording rec = new Recording(6L, "range-structured-next");
        BattleSession session = rec.session;

        GameUnit caster = mock(GameUnit.class);
        when(caster.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(caster.getObjectId()).thenReturn(60001L);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);

        when(caster.getPosX()).thenReturn((double) (0));
        when(caster.getPosY()).thenReturn((double) (0));
        when(caster.getPosZ()).thenReturn((double) (0));

        GameUnit inRange = mock(GameUnit.class);
        when(inRange.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(inRange.getObjectId()).thenReturn(60002L);
        when(inRange.isDead()).thenReturn(false);
        when(inRange.getPosX()).thenReturn((double) (1));
        when(inRange.getPosY()).thenReturn((double) (0));
        when(inRange.getPosZ()).thenReturn((double) (0));
        markEnemies(caster, inRange);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(inRange);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(91005);
        cfg.setEffectType(EffectType.RANGE);
        cfg.setTargetType(TargetType.ENEMY);
        cfg.setRange(6);
        cfg.setDuration(2000);
        cfg.setIntervalTime(500);
        cfg.setRangeTimes(1);
        cfg.setIntervalNextEffects(List.of(new NextEffectCfg(90001, 0, List.of())));
        cfg.setIntervalNextEffectIds(List.of(90002));

        RangeEffect range = new RangeEffect(cfg, caster, Collections.emptyList(), 1000,
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO), new BattleMathService(BattleValueFactoryServices.DAO));
        range.bindAccessFallback(QuerySupport.access());
        session.addEffect(range, 1000);

        assertEquals(List.of(60002L), rec.triggeredTargetsByStructuredNext);
        assertEquals(List.of(), rec.triggeredTargets);

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(inRange.getObjectId(), "end");
    }

    @Test
    @DisplayName("无intervalNext链时仍应触发命中被动（对齐C++ OnSkillHitTarget）")
    void noIntervalNextShouldStillTriggerHitPassive() {
        Recording rec = new Recording(7L, "range-passive-only");
        BattleSession session = rec.session;

        GameUnit caster = mock(GameUnit.class);
        when(caster.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(caster.getObjectId()).thenReturn(70001L);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);

        when(caster.getPosX()).thenReturn((double) (0));
        when(caster.getPosY()).thenReturn((double) (0));
        when(caster.getPosZ()).thenReturn((double) (0));

        GameUnit inRange = mock(GameUnit.class);
        when(inRange.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(inRange.getObjectId()).thenReturn(70002L);
        when(inRange.isDead()).thenReturn(false);
        when(inRange.getPosX()).thenReturn((double) (1));
        when(inRange.getPosY()).thenReturn((double) (0));
        when(inRange.getPosZ()).thenReturn((double) (0));
        markEnemies(caster, inRange);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(inRange);

        PassiveSkillConfig passive = new PassiveSkillConfig();
        passive.setPassiveSkillId(97001);
        PassiveConfigServices.SKILL.addTriggerType(passive, PassiveSkillTriggerType.SKILL_ATTACK);
        PassiveConfigServices.SKILL.setTriggerRatePermille(passive, 1000);
        PassiveConfigServices.SKILL.setTargetType(passive, PassiveSkillTargetType.SELF);
        PassiveConfigServices.SKILL.setTriggerNextEffectIds(passive, List.of(99001));

        session.getCapabilityBundle().getPassiveSkillConfig().register(passive);
        session.getPassiveSkillManager().addPassiveSkill(caster, 97001, 1000);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(91006);
        cfg.setEffectType(EffectType.RANGE);
        cfg.setTargetType(TargetType.ENEMY);
        cfg.setRange(6);
        cfg.setDuration(2000);
        cfg.setIntervalTime(500);
        cfg.setRangeTimes(1);

        RangeEffect range = new RangeEffect(cfg, caster, Collections.emptyList(), 1000,
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO), new BattleMathService(BattleValueFactoryServices.DAO));
        range.bindAccessFallback(QuerySupport.access());
        session.addEffect(range, 1000);

        assertTrue(rec.triggeredEffectIds.contains(99001));

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(inRange.getObjectId(), "end");
    }

    @Test
    @DisplayName("扇形：目标与AOE中心重合时直接命中（对齐 C++ checkPos.Equal(m_CurPos)）")
    void sectorCenterOverlapShouldHit() {
        Recording rec = new Recording(8L, "sector-center-overlap");
        BattleSession session = rec.session;

        GameUnit caster = mock(GameUnit.class);
        when(caster.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(caster.getObjectId()).thenReturn(80001L);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);

        when(caster.getPosX()).thenReturn((double) (5));
        when(caster.getPosY()).thenReturn((double) (0));
        when(caster.getPosZ()).thenReturn((double) (5));
        when(caster.getDirectionX()).thenReturn((float) (1));
        when(caster.getDirectionY()).thenReturn((float) (0));
        when(caster.getDirectionZ()).thenReturn((float) (0));

        // 目标恰好站在 AOE 中心（与施法者位置重合）
        GameUnit targetAtCenter = mock(GameUnit.class);
        when(targetAtCenter.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(targetAtCenter.getObjectId()).thenReturn(80002L);
        when(targetAtCenter.isDead()).thenReturn(false);
        when(targetAtCenter.getPosX()).thenReturn((double) (5));
        when(targetAtCenter.getPosY()).thenReturn((double) (0));
        when(targetAtCenter.getPosZ()).thenReturn((double) (5));
        markEnemies(caster, targetAtCenter);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(targetAtCenter);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(91010);
        cfg.setEffectType(EffectType.RANGE);
        cfg.setTargetType(TargetType.ENEMY);
        cfg.setRangeShapeType(RangeShapeType.SECTOR);
        cfg.setRangePar1(10.0f);  // 半径
        cfg.setRangePar2(1.0f);   // 弧度（约57度）
        cfg.setDuration(2000);
        cfg.setIntervalTime(1000);
        cfg.setRangeTimes(1);
        cfg.setIntervalNextEffectIds(List.of(90001));

        RangeEffect range = new RangeEffect(cfg, caster, Collections.emptyList(), 1000,
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO), new BattleMathService(BattleValueFactoryServices.DAO));
        range.bindAccessFallback(QuerySupport.access());
        session.addEffect(range, 1000);

        // 目标在中心应直接命中
        assertEquals(List.of(80002L), rec.triggeredTargets,
            "Target at AOE center should be hit in SECTOR shape (C++ center-overlap special case)");

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(targetAtCenter.getObjectId(), "end");
    }

    @Test
    @DisplayName("releaseTimeDelay：Begin 同拍与延迟期内都不应提前触发命中扫描（对齐 C++ n32ReleaseTimeDelay）")
    void releaseTimeDelayShouldSuppressEarlyScans() {
        Recording rec = new Recording(9L, "release-time-delay");
        BattleSession session = rec.session;

        GameUnit caster = mock(GameUnit.class);
        when(caster.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(caster.getObjectId()).thenReturn(90001L);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);

        when(caster.getPosX()).thenReturn((double) (0));
        when(caster.getPosY()).thenReturn((double) (0));
        when(caster.getPosZ()).thenReturn((double) (0));

        GameUnit inRange = mock(GameUnit.class);
        when(inRange.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(inRange.getObjectId()).thenReturn(90002L);
        when(inRange.isDead()).thenReturn(false);
        when(inRange.getPosX()).thenReturn((double) (1));
        when(inRange.getPosY()).thenReturn((double) (0));
        when(inRange.getPosZ()).thenReturn((double) (0));
        markEnemies(caster, inRange);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(inRange);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(91011);
        cfg.setEffectType(EffectType.RANGE);
        cfg.setTargetType(TargetType.ENEMY);
        cfg.setRange(6);
        cfg.setDuration(5000);
        cfg.setIntervalTime(500);
        cfg.setRangeTimes(3);
        cfg.setReleaseTimeDelay(2000);  // 2秒前摇
        cfg.setIntervalNextEffectIds(List.of(90001));

        long t0 = 1000;
        RangeEffect range = new RangeEffect(cfg, caster, Collections.emptyList(), t0,
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO), new BattleMathService(BattleValueFactoryServices.DAO));
        range.bindAccessFallback(QuerySupport.access());
        session.addEffect(range, t0);

        // 对齐 C++：Begin 末尾虽然会调用一次 Update，但 releaseTimeDelay 检查在前，
        // 因此前摇期间连 Begin 同拍都不应提前触发命中扫描。
        assertEquals(List.of(), rec.triggeredTargets,
            "Begin 同拍不应绕过 releaseTimeDelay 提前触发 interval");

        // t0+500=1500：仍在 releaseTimeDelay(2000) 范围内，不应触发
        session.getEffectManager().tick(t0 + 500, 500);
        assertEquals(List.of(), rec.triggeredTargets,
            "Should NOT trigger interval during releaseTimeDelay period (500ms into delay)");

        // t0+1500=2500：仍在 releaseTimeDelay(2000) 范围内
        session.getEffectManager().tick(t0 + 1500, 1000);
        assertEquals(List.of(), rec.triggeredTargets,
            "Should NOT trigger interval during releaseTimeDelay period (1500ms into delay)");

        // t0+2500=3500：已过 releaseTimeDelay(2000)，此时首个 Update 应立即触发一次
        session.getEffectManager().tick(t0 + 2500, 1000);
        assertEquals(List.of(90002L), rec.triggeredTargets,
            "Should trigger first interval immediately after releaseTimeDelay expires");

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(inRange.getObjectId(), "end");
    }

    @Test
    @DisplayName("次数用完后仍保持lifeTime存活（对齐 C++ m_RangeTimes >= n32RangeTimes 但 lifeTime 未到）")
    void rangeTimesExhaustedStillAliveDuringLifeTime() {
        Recording rec = new Recording(10L, "times-exhausted-alive");
        BattleSession session = rec.session;

        GameUnit caster = mock(GameUnit.class);
        when(caster.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(caster.getObjectId()).thenReturn(100001L);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);

        when(caster.getPosX()).thenReturn((double) (0));
        when(caster.getPosY()).thenReturn((double) (0));
        when(caster.getPosZ()).thenReturn((double) (0));

        GameUnit inRange = mock(GameUnit.class);
        when(inRange.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(inRange.getObjectId()).thenReturn(100002L);
        when(inRange.isDead()).thenReturn(false);
        when(inRange.getPosX()).thenReturn((double) (1));
        when(inRange.getPosY()).thenReturn((double) (0));
        when(inRange.getPosZ()).thenReturn((double) (0));
        markEnemies(caster, inRange);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(inRange);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(91012);
        cfg.setEffectType(EffectType.RANGE);
        cfg.setTargetType(TargetType.ENEMY);
        cfg.setRange(6);
        cfg.setDuration(5000);    // lifeTime=5秒
        cfg.setIntervalTime(500);
        cfg.setRangeTimes(1);     // 只触发1次
        cfg.setRangeHasEffect(true);
        cfg.setIntervalNextEffectIds(List.of(90001));

        long t0 = 1000;
        RangeEffect range = new RangeEffect(cfg, caster, Collections.emptyList(), t0,
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO), new BattleMathService(BattleValueFactoryServices.DAO));
        range.bindAccessFallback(QuerySupport.access());
        session.addEffect(range, t0);

        // begin 触发 1 次（次数用完）
        assertEquals(List.of(100002L), rec.triggeredTargets);

        // t0+1000=2000：次数已用完，但 lifeTime 未到，Range 不应结束（仍作为视野对象存活）
        session.getEffectManager().tick(t0 + 1000, 1000);
        assertTrue(range.isActive(), "Range should still be active when times exhausted but lifeTime not expired");
        // 不应再触发更多命中
        assertEquals(List.of(100002L), rec.triggeredTargets,
            "No more interval triggers after rangeTimes exhausted");

        // t0+3000=4000：lifeTime 仍未到（5000ms），Range 应继续存活
        session.getEffectManager().tick(t0 + 3000, 2000);
        assertTrue(range.isActive(), "Range should still be alive at 3000ms (lifeTime=5000ms)");

        // t0+5001=6001：lifeTime 已过（>5000ms），Range 应结束
        session.getEffectManager().tick(t0 + 5001, 2001);
        assertTrue(!range.isActive(), "Range should end after lifeTime expired");

        // 有视野表现时，结束应下行 RangeEffectEnd
        assertTrue(rec.rangeModelEnds.size() > 0,
            "Should emit RangeEffectEnd when rangeHasEffect=true and lifeTime expires");

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(inRange.getObjectId(), "end");
    }

    @Test
    @DisplayName("目标类型过滤：AffectBuilding=false 时 Range 不应命中建筑，但仍应命中怪物")
    void rangeShouldSkipBuildingTargetsWhenAffectBuildingFalse() {
        Recording rec = new Recording(11L, "range-filter-building");
        BattleSession session = rec.session;

        GameUnit caster = mock(GameUnit.class);
        when(caster.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(caster.getObjectId()).thenReturn(110001L);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);

        when(caster.getPosX()).thenReturn((double) (0));
        when(caster.getPosY()).thenReturn((double) (0));
        when(caster.getPosZ()).thenReturn((double) (0));

        GameUnit building = mock(GameUnit.class);
        when(building.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(building.getObjectId()).thenReturn(110002L);
        when(building.isDead()).thenReturn(false);
        when(building.isDestroyed()).thenReturn(false);
        when(building.getPosX()).thenReturn((double) (1));
        when(building.getPosY()).thenReturn((double) (0));
        when(building.getPosZ()).thenReturn((double) (0));
        when(building.getObjectType()).thenReturn(GameObjectType.BUILDING);

        GameUnit monster = mock(GameUnit.class);
        when(monster.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(monster.getObjectId()).thenReturn(110003L);
        when(monster.isDead()).thenReturn(false);
        when(monster.isDestroyed()).thenReturn(false);
        when(monster.getPosX()).thenReturn((double) (2));
        when(monster.getPosY()).thenReturn((double) (0));
        when(monster.getPosZ()).thenReturn((double) (0));
        when(monster.getObjectType()).thenReturn(GameObjectType.MONSTER);

        markEnemies(caster, building);
        markEnemies(caster, monster);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(building);
        session.getCapabilityBundle().registerUnit(monster);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(91013);
        cfg.setEffectType(EffectType.RANGE);
        cfg.setTargetType(TargetType.ENEMY);
        cfg.setAffectBuilding(false);
        cfg.setAffectMonster(true);
        cfg.setRange(6);
        cfg.setMaxTargets(10);
        cfg.setDuration(2000);
        cfg.setIntervalTime(500);
        cfg.setRangeTimes(1);
        cfg.setIntervalNextEffectIds(List.of(90001));

        RangeEffect range = new RangeEffect(cfg, caster, Collections.emptyList(), 1000,
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO), new BattleMathService(BattleValueFactoryServices.DAO));
        range.bindAccessFallback(QuerySupport.access());
        session.addEffect(range, 1000);

        assertEquals(List.of(110003L), rec.triggeredTargets,
            "Range 应跳过建筑目标，只命中仍被允许的怪物/NPC 目标");

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(building.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(monster.getObjectId(), "end");
    }
}
