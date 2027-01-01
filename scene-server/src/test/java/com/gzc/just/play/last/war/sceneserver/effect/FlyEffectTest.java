package com.gzc.just.play.last.war.sceneserver.effect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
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
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.config.FlyEmitType;
import com.gzc.just.play.last.war.sceneserver.config.TargetType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;

@DisplayName("FlyEffect闭环测试")
class FlyEffectTest {

    private static final class Recording {
        final BattleSession session;

        final List<Long> triggeredTargets = new CopyOnWriteArrayList<>();

        private Recording(long battleId, String battleName) {
            BattleComponent component =
                BattleSessions.createComponent(battleId, battleName, SceneBattleType.MATCH);
            session = component.battleSession();
            BattleEffectChainFacade facadeSpy = spy(session.getEffectChainFacade());
            doAnswer(invocation -> {
                recordTargets(invocation.getArgument(2));
                return null;
            }).when(facadeSpy).addEffectsFromCfg(any(), any(), any(), anyLong(),
                any(), any(), any(), any());
            doAnswer(invocation -> {
                recordTargets(invocation.getArgument(2));
                return null;
            }).when(facadeSpy).addEffectsFromNextCfgs(any(), any(), any(), anyLong(),
                any(), any(), any(), any());
            ((BattleEffectChainAccessImpl) session.getCapabilityBundle().getEffectChain())
                .bindEffectChainFacade(facadeSpy);
        }

        private void recordTargets(List<GameUnit> targets) {
            if (targets == null) {
                return;
            }
            for (GameUnit t : targets) {
                if (t != null) {
                    triggeredTargets.add(t.getObjectId());
                }
            }
        }
    }

    private static GameUnit mockUnit(long id, double x, double z) {
        GameUnit u = mock(GameUnit.class);
        Position pos = new Position(x, 0, z);
        when(u.getObjectId()).thenReturn(id);
        when(u.getMasterGuid()).thenReturn(0L);
        when(u.isDead()).thenReturn(false);
        when(u.isDestroyed()).thenReturn(false);
        when(u.isActive()).thenReturn(true);

        when(u.getPosX()).thenReturn(pos.getX());
        when(u.getPosY()).thenReturn(pos.getY());
        when(u.getPosZ()).thenReturn(pos.getZ());
        return u;
    }

    private static void markEnemies(GameUnit caster, GameUnit target) {
        when(caster.getCamp()).thenReturn(GameObjectCamp.CAMP_1);
        when(target.getCamp()).thenReturn(GameObjectCamp.CAMP_2);
    }

    @Test
    @DisplayName("FOLLOW：到达命中时刻后触发hitNextEffectIds（最小闭环）")
    void triggersHitNextEffectsWhenArrived_follow() {
        Recording rec = new Recording(3L, "fly-test");
        BattleSession session = rec.session;

        GameUnit caster = mockUnit(30001L, 0, 0);
        when(caster.getDirectionX()).thenReturn((float) (1));
        when(caster.getDirectionY()).thenReturn((float) (0));
        when(caster.getDirectionZ()).thenReturn((float) (0));

        GameUnit target = mockUnit(30002L, 10, 0);

        markEnemies(caster, target);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(target);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(92001);
        cfg.setEffectType(EffectType.FLY);
        cfg.setTargetType(TargetType.ENEMY);
        cfg.setFlyEmitType(FlyEmitType.FOLLOW);
        cfg.setProjectileSpeed(10f); // 10单位/秒，dist=10 -> 1s
        cfg.setHitNextEffectIds(List.of(90001));

        FlyEffect fly = new FlyEffect(cfg, caster, Collections.singletonList(target), 1000, QuerySupport.access(),
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO), new BattleMathService(BattleValueFactoryServices.DAO));
        fly.bindAccessFallback(QuerySupport.access());
        session.addEffect(fly, 1000);

        // 0.5s：未到（移动到 x=5）
        session.getEffectManager().tick(1500, 500);
        assertEquals(List.of(), rec.triggeredTargets);

        // 1.0s：到点（移动到 x=10 并进入命中队列）
        session.getEffectManager().tick(2000, 500);
        assertEquals(List.of(), rec.triggeredTargets);

        // 1.5s：下一帧消费命中队列（对齐 C++ m_lEmitHitTargetArr）
        session.getEffectManager().tick(2500, 500);
        assertEquals(List.of(30002L), rec.triggeredTargets);

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(target.getObjectId(), "end");
    }

    @Test
    @DisplayName("DIRECT：穿透时可命中多个目标（分帧检测）")
    void directPenetrateHitsMultipleTargets() {
        Recording rec = new Recording(4L, "fly-direct-penetrate");
        BattleSession session = rec.session;

        GameUnit caster = mockUnit(40001L, 0, 0);
        when(caster.getDirectionX()).thenReturn((float) (1));
        when(caster.getDirectionY()).thenReturn((float) (0));
        when(caster.getDirectionZ()).thenReturn((float) (0));

        GameUnit t1 = mockUnit(40002L, 5, 0);
        GameUnit t2 = mockUnit(40003L, 10, 0);

        markEnemies(caster, t1);
        markEnemies(caster, t2);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(t1);
        session.getCapabilityBundle().registerUnit(t2);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(92002);
        cfg.setEffectType(EffectType.FLY);
        cfg.setTargetType(TargetType.ENEMY);
        cfg.setFlyEmitType(FlyEmitType.DIRECT);
        cfg.setProjectileSpeed(10f);
        cfg.setProjectileCollideRadius(0.2f);
        cfg.setProjectilePenetrate(true);
        cfg.setRange(100);
        cfg.setHitNextEffectIds(List.of(90001));

        FlyEffect fly = new FlyEffect(cfg, caster, List.of(), 1000, QuerySupport.access(),
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO), new BattleMathService(BattleValueFactoryServices.DAO));
        fly.bindAccessFallback(QuerySupport.access());
        session.addEffect(fly, 1000);

        // 对齐 C++：碰撞检测发生在“移动前”，因此同一帧只能命中当前位置附近的目标。
        session.getEffectManager().tick(1500, 500); // 0->5
        session.getEffectManager().tick(2000, 500); // 在 x=5 命中 t1，入命中队列，再移动到 x=10
        session.getEffectManager().tick(2500, 500); // 消费 t1 命中队列，并在 x=10 命中 t2 入队
        session.getEffectManager().tick(3000, 500); // 消费 t2 命中队列

        assertEquals(2, rec.triggeredTargets.size());

        Set<Long> got = new HashSet<>(rec.triggeredTargets);
        assertEquals(Set.of(40002L, 40003L), got);

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(t1.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(t2.getObjectId(), "end");
    }

    @Test
    @DisplayName("DIRECT：非穿透命中后立即结束（只命中首个目标）")
    void directNonPenetrateStopsAtFirstHit() {
        Recording rec = new Recording(5L, "fly-direct-non-penetrate");
        BattleSession session = rec.session;

        GameUnit caster = mockUnit(50001L, 0, 0);
        when(caster.getDirectionX()).thenReturn((float) (1));
        when(caster.getDirectionY()).thenReturn((float) (0));
        when(caster.getDirectionZ()).thenReturn((float) (0));

        GameUnit t1 = mockUnit(50002L, 5, 0);
        GameUnit t2 = mockUnit(50003L, 10, 0);

        markEnemies(caster, t1);
        markEnemies(caster, t2);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(t1);
        session.getCapabilityBundle().registerUnit(t2);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(92003);
        cfg.setEffectType(EffectType.FLY);
        cfg.setTargetType(TargetType.ENEMY);
        cfg.setFlyEmitType(FlyEmitType.DIRECT);
        cfg.setProjectileSpeed(10f);
        cfg.setProjectileCollideRadius(0.2f);
        cfg.setProjectilePenetrate(false);
        cfg.setRange(100);
        cfg.setHitNextEffectIds(List.of(90001));

        FlyEffect fly = new FlyEffect(cfg, caster, List.of(), 1000, QuerySupport.access(),
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO), new BattleMathService(BattleValueFactoryServices.DAO));
        fly.bindAccessFallback(QuerySupport.access());
        session.addEffect(fly, 1000);

        session.getEffectManager().tick(1500, 500);
        session.getEffectManager().tick(2000, 500); // 命中 t1 入队并结束
        session.getEffectManager().tick(2500, 500); // 消费命中队列

        // t1 在 x=5，先被命中；非穿透不应继续命中 t2
        assertEquals(List.of(50002L), rec.triggeredTargets);

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(t1.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(t2.getObjectId(), "end");
    }

    @Test
    @DisplayName("BOUNCE_NO_REPEAT：命中后按范围选择下一个目标继续弹跳")
    void bounceNoRepeatChainsToNextTarget() {
        Recording rec = new Recording(6L, "fly-bounce");
        BattleSession session = rec.session;

        GameUnit caster = mockUnit(60001L, 0, 0);
        when(caster.getDirectionX()).thenReturn((float) (1));
        when(caster.getDirectionY()).thenReturn((float) (0));
        when(caster.getDirectionZ()).thenReturn((float) (0));

        GameUnit a = mockUnit(60002L, 10, 0);
        GameUnit b = mockUnit(60003L, 15, 0);

        markEnemies(caster, a);
        markEnemies(caster, b);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(a);
        session.getCapabilityBundle().registerUnit(b);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(92004);
        cfg.setEffectType(EffectType.FLY);
        cfg.setTargetType(TargetType.ENEMY);
        cfg.setFlyEmitType(FlyEmitType.BOUNCE_NO_REPEAT);
        cfg.setBounceMaxCount(1); // 允许弹跳 1 次（A -> B）
        cfg.setBounceSearchRange(100);
        cfg.setProjectileSpeed(10f);
        cfg.setHitNextEffectIds(List.of(90001));

        FlyEffect fly = new FlyEffect(cfg, caster, List.of(a, b), 1000, QuerySupport.access(),
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO), new BattleMathService(BattleValueFactoryServices.DAO));
        fly.bindAccessFallback(QuerySupport.access());
        session.addEffect(fly, 1000);

        // 0.5s：未命中 A
        session.getEffectManager().tick(1500, 500);
        assertEquals(List.of(), rec.triggeredTargets);

        // 1.0s：命中 A 并生成下一枚弹跳投射物（A -> B），命中在队列中下一帧结算
        session.getEffectManager().tick(2000, 500);
        assertEquals(List.of(), rec.triggeredTargets);

        // 1.5s：消费 A 命中队列；同时 B 命中入队
        session.getEffectManager().tick(2500, 500);
        assertEquals(List.of(60002L), rec.triggeredTargets);

        // 2.0s：消费 B 命中队列
        session.getEffectManager().tick(3000, 500);
        assertEquals(List.of(60002L, 60003L), rec.triggeredTargets);

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(a.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(b.getObjectId(), "end");
    }

    @Test
    @DisplayName("BOOMERANG：lifeTime 到期后转向回旋，回到施法者后结束")
    void boomerangTurnsBackAndEndsWhenReturned() {
        Recording rec = new Recording(7L, "fly-boomerang");
        BattleSession session = rec.session;

        GameUnit caster = mockUnit(70001L, 0, 0);
        when(caster.getDirectionX()).thenReturn((float) (1));
        when(caster.getDirectionY()).thenReturn((float) (0));
        when(caster.getDirectionZ()).thenReturn((float) (0));
        session.getCapabilityBundle().registerUnit(caster);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(92005);
        cfg.setEffectType(EffectType.FLY);
        cfg.setTargetType(TargetType.ENEMY);
        cfg.setFlyEmitType(FlyEmitType.BOOMERANG);
        cfg.setProjectileSpeed(10f);
        cfg.setDuration(1000); // 前飞阶段 1s，之后进入回旋返回
        cfg.setRange(100);

        FlyEffect fly = new FlyEffect(cfg, caster, List.of(), 1000, QuerySupport.access(),
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO), new BattleMathService(BattleValueFactoryServices.DAO));
        fly.bindAccessFallback(QuerySupport.access());
        session.addEffect(fly, 1000);
        assertEquals(1, session.getEffectManager().getActiveEffectCount());

        session.getEffectManager().tick(1500, 500);
        assertEquals(1, session.getEffectManager().getActiveEffectCount());

        session.getEffectManager().tick(2000, 500);
        assertEquals(1, session.getEffectManager().getActiveEffectCount());

        // 2500：前飞 lifeTime 到期，转向回旋
        session.getEffectManager().tick(2500, 500);
        assertEquals(1, session.getEffectManager().getActiveEffectCount());

        // 3000：进入回旋后的第一帧（对齐 C++：转向帧不移动，因此此时仍未回到 caster）
        session.getEffectManager().tick(3000, 500);
        assertEquals(1, session.getEffectManager().getActiveEffectCount());

        // 3500：回到 caster，效果结束被移除
        session.getEffectManager().tick(3500, 500);
        assertEquals(0, session.getEffectManager().getActiveEffectCount());

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
    }

    @Test
    @DisplayName("AREA：按 intervalTime 周期性命中范围内目标（可重复）")
    void areaHitsTargetsByInterval() {
        Recording rec = new Recording(8L, "fly-area");
        BattleSession session = rec.session;

        GameUnit caster = mockUnit(80001L, 0, 0);
        when(caster.getDirectionX()).thenReturn((float) (1));
        when(caster.getDirectionY()).thenReturn((float) (0));
        when(caster.getDirectionZ()).thenReturn((float) (0));

        GameUnit t1 = mockUnit(80002L, 0, 0);
        markEnemies(caster, t1);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(t1);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(92006);
        cfg.setEffectType(EffectType.FLY);
        cfg.setTargetType(TargetType.ENEMY);
        cfg.setFlyEmitType(FlyEmitType.AREA);
        cfg.setProjectileSpeed(10f);
        cfg.setProjectileCollideRadius(100.0f);

        cfg.setIntervalTime(500);
        cfg.setDuration(2000);
        cfg.setRange(100);
        cfg.setHitNextEffectIds(List.of(90001));

        FlyEffect fly = new FlyEffect(cfg, caster, List.of(), 1000, QuerySupport.access(),
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO), new BattleMathService(BattleValueFactoryServices.DAO));
        fly.bindAccessFallback(QuerySupport.access());
        session.addEffect(fly, 1000);

        // 1500：触发一次（入命中队列）
        session.getEffectManager().tick(1500, 500);
        // 2000：消费第一次命中，并再触发一次（再次入队）
        session.getEffectManager().tick(2000, 500);
        // 2500：消费第二次命中
        session.getEffectManager().tick(2500, 500);

        assertEquals(List.of(80002L, 80002L), rec.triggeredTargets);

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(t1.getObjectId(), "end");
    }

    @Test
    @DisplayName("DIRECT：在 battle 的小步长 tick 下可稳定命中目标（对齐 C++：按当前位置碰撞）")
    void directShouldHitTargetWithSmallTicks() {
        Recording rec = new Recording(55L, "fly-direct-small-tick");
        BattleSession session = rec.session;

        GameUnit caster = mockUnit(55001L, 0, 0);
        when(caster.getDirectionX()).thenReturn((float) (1));
        when(caster.getDirectionY()).thenReturn((float) (0));
        when(caster.getDirectionZ()).thenReturn((float) (0));

        GameUnit t1 = mockUnit(55002L, 5, 0);
        markEnemies(caster, t1);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(t1);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(92031);
        cfg.setEffectType(EffectType.FLY);
        cfg.setTargetType(TargetType.ENEMY);
        cfg.setFlyEmitType(FlyEmitType.DIRECT);
        cfg.setProjectileSpeed(20f); // 每 50ms 走 1 个单位
        cfg.setProjectileCollideRadius(0.2f);
        cfg.setProjectilePenetrate(false);
        cfg.setRange(100);
        cfg.setHitNextEffectIds(List.of(90001));

        FlyEffect fly = new FlyEffect(cfg, caster, List.of(), 1000, QuerySupport.access(),
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO), new BattleMathService(BattleValueFactoryServices.DAO));
        fly.bindAccessFallback(QuerySupport.access());
        session.addEffect(fly, 1000);

        // 对齐实际 battle：50ms 固定步长。碰撞检测发生在“移动前”，因此会在到达 x=5 后下一帧命中。
        for (int i = 1; i <= 10; i++) {
            session.getEffectManager().tick(1000L + i * 50L, 50);
        }

        assertEquals(List.of(55002L), rec.triggeredTargets);

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(t1.getObjectId(), "end");
    }

    @Test
    @DisplayName("AUTO_FIND：仅从搜索范围内的合法目标里选取并命中")
    void autoFindShouldPickTargetWithinSearchRange() {
        Recording rec = new Recording(93L, "fly-auto-find");
        BattleSession session = rec.session;

        GameUnit caster = mockUnit(93001L, 0, 0);
        when(caster.getDirectionX()).thenReturn((float) (1));
        when(caster.getDirectionY()).thenReturn((float) (0));
        when(caster.getDirectionZ()).thenReturn((float) (0));

        GameUnit inRange = mockUnit(93002L, 5, 0);
        GameUnit outRange = mockUnit(93003L, 30, 0);
        markEnemies(caster, inRange);
        markEnemies(caster, outRange);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(inRange);
        session.getCapabilityBundle().registerUnit(outRange);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(92093);
        cfg.setEffectType(EffectType.FLY);
        cfg.setTargetType(TargetType.ENEMY);
        cfg.setFlyEmitType(FlyEmitType.AUTO_FIND);
        cfg.setProjectileSpeed(10f);
        cfg.setBounceSearchRange(10f); // 仅 inRange 落在自动寻敌范围内
        cfg.setHitNextEffectIds(List.of(90001));

        FlyEffect fly = new FlyEffect(cfg, caster, List.of(), 1000, QuerySupport.access(),
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO), new BattleMathService(BattleValueFactoryServices.DAO));
        fly.bindAccessFallback(QuerySupport.access());
        session.addEffect(fly, 1000);

        // 1500：命中 inRange 入队；2000：消费命中队列
        session.getEffectManager().tick(1500, 500);
        session.getEffectManager().tick(2000, 500);

        assertEquals(List.of(93002L), rec.triggeredTargets,
            "AUTO_FIND 应只从搜索范围内合法目标里选择，不应误命中范围外单位");

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(inRange.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(outRange.getObjectId(), "end");
    }

    @Test
    @DisplayName("FOLLOW：目标 destroyed 后投射物应提前结束（对齐 C++ GetExpire）")
    void followEndsWhenTargetDestroyed() {

        Recording rec = new Recording(91L, "fly-follow-destroyed");
        BattleSession session = rec.session;

        GameUnit caster = mockUnit(91001L, 0, 0);
        when(caster.getDirectionX()).thenReturn((float) (1));
        when(caster.getDirectionY()).thenReturn((float) (0));
        when(caster.getDirectionZ()).thenReturn((float) (0));

        GameUnit target = mockUnit(91002L, 20, 0);
        markEnemies(caster, target);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(target);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(92091);
        cfg.setEffectType(EffectType.FLY);
        cfg.setTargetType(TargetType.ENEMY);
        cfg.setFlyEmitType(FlyEmitType.FOLLOW);
        cfg.setProjectileSpeed(10f); // dist=20, 2s 到达
        cfg.setHitNextEffectIds(List.of(90001));

        FlyEffect fly = new FlyEffect(cfg, caster, Collections.singletonList(target), 1000, QuerySupport.access(),
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO), new BattleMathService(BattleValueFactoryServices.DAO));
        fly.bindAccessFallback(QuerySupport.access());
        session.addEffect(fly, 1000);

        // 0.5s：正常推进
        session.getEffectManager().tick(1500, 500);
        assertEquals(1, session.getEffectManager().getActiveEffectCount());

        // 标记目标 destroyed（对齐 C++ SetExpire(TRUE)）
        when(target.isDestroyed()).thenReturn(true);

        // 1.0s：发现目标 destroyed，投射物应提前结束
        session.getEffectManager().tick(2000, 500);
        assertEquals(0, session.getEffectManager().getActiveEffectCount());

        // 不应有任何命中触发
        assertEquals(List.of(), rec.triggeredTargets);

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(target.getObjectId(), "end");
    }

    @Test
    @DisplayName("FOLLOW：目标 onHitPos 偏移应影响追踪命中时刻")
    void followShouldTrackTargetOnHitPosition() {
        Recording rec = new Recording(920L, "fly-follow-onhit-pos");
        BattleSession session = rec.session;

        GameUnit caster = mockUnit(92011L, 0, 0);
        when(caster.getDirectionX()).thenReturn((float) (1));
        when(caster.getDirectionY()).thenReturn((float) (0));
        when(caster.getDirectionZ()).thenReturn((float) (0));

        GameUnit target = mockUnit(92012L, 10, 0);
        markEnemies(caster, target);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(target);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(92191);
        cfg.setEffectType(EffectType.FLY);
        cfg.setTargetType(TargetType.ENEMY);
        cfg.setFlyEmitType(FlyEmitType.FOLLOW);
        cfg.setProjectileSpeed(10f);
        cfg.setHitNextEffectIds(List.of(90001));

        FlyEffect fly = new FlyEffect(cfg, caster, Collections.singletonList(target), 1000, QuerySupport.access(),
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO), new BattleMathService(BattleValueFactoryServices.DAO));
        fly.bindAccessFallback(QuerySupport.access());
        session.addEffect(fly, 1000);

        session.getEffectManager().tick(1500, 500);
        assertEquals(List.of(), rec.triggeredTargets);
        session.getEffectManager().tick(2000, 500);
        assertEquals(List.of(), rec.triggeredTargets);
        session.getEffectManager().tick(2500, 500);
        assertEquals(List.of(92012L), rec.triggeredTargets, "应按 onHitPos=6 提前命中，而不是继续追到普通站位 x=10");

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(target.getObjectId(), "end");
    }

    @Test
    @DisplayName("DIRECT：施法者 emitPos 偏移应影响投射物起飞点")
    void directShouldStartFromCasterEmitPosition() {
        Recording rec = new Recording(921L, "fly-direct-emit-pos");
        BattleSession session = rec.session;

        GameUnit caster = mockUnit(92101L, 0, 0);
        when(caster.getEmitPosOffsetOverride()).thenReturn(
            new com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3(9, 0, 0));
        when(caster.getDirectionX()).thenReturn((float) (1));
        when(caster.getDirectionY()).thenReturn((float) (0));
        when(caster.getDirectionZ()).thenReturn((float) (0));

        GameUnit target = mockUnit(92102L, 10, 0);
        markEnemies(caster, target);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(target);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(92192);
        cfg.setEffectType(EffectType.FLY);
        cfg.setTargetType(TargetType.ENEMY);
        cfg.setFlyEmitType(FlyEmitType.DIRECT);
        cfg.setProjectileSpeed(10f);
        cfg.setProjectileCollideRadius(0.2f);
        cfg.setProjectilePenetrate(false);
        cfg.setRange(100);
        cfg.setHitNextEffectIds(List.of(90001));

        FlyEffect fly = new FlyEffect(cfg, caster, List.of(), 1000, QuerySupport.access(),
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO), new BattleMathService(BattleValueFactoryServices.DAO));
        fly.bindAccessFallback(QuerySupport.access());
        session.addEffect(fly, 1000);

        session.getEffectManager().tick(1100, 100);
        session.getEffectManager().tick(1200, 100);
        session.getEffectManager().tick(1300, 100);

        assertEquals(List.of(92102L), rec.triggeredTargets, "应从 emitPos=9 起飞并在短时间内命中 x=10 目标");

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(target.getObjectId(), "end");
    }

    @Test
    @DisplayName("DIRECT：碰撞检测跳过 destroyed 目标（对齐 C++ GetExpire 过滤）")
    void directSkipsDestroyedTargetInCollision() {

        Recording rec = new Recording(92L, "fly-direct-destroyed");
        BattleSession session = rec.session;

        GameUnit caster = mockUnit(92001L, 0, 0);
        when(caster.getDirectionX()).thenReturn((float) (1));
        when(caster.getDirectionY()).thenReturn((float) (0));
        when(caster.getDirectionZ()).thenReturn((float) (0));

        // t1 在 x=5 且 destroyed，t2 在 x=10 正常
        GameUnit t1 = mockUnit(92002L, 5, 0);
        GameUnit t2 = mockUnit(92003L, 10, 0);

        markEnemies(caster, t1);
        markEnemies(caster, t2);

        // t1 标记 destroyed
        when(t1.isDestroyed()).thenReturn(true);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(t1);
        session.getCapabilityBundle().registerUnit(t2);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(92092);
        cfg.setEffectType(EffectType.FLY);
        cfg.setTargetType(TargetType.ENEMY);
        cfg.setFlyEmitType(FlyEmitType.DIRECT);
        cfg.setProjectileSpeed(10f);
        cfg.setProjectileCollideRadius(0.2f);
        cfg.setProjectilePenetrate(true);
        cfg.setRange(100);
        cfg.setHitNextEffectIds(List.of(90001));

        FlyEffect fly = new FlyEffect(cfg, caster, List.of(), 1000, QuerySupport.access(),
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO), new BattleMathService(BattleValueFactoryServices.DAO));
        fly.bindAccessFallback(QuerySupport.access());
        session.addEffect(fly, 1000);

        // 多帧推进，穿过 t1(destroyed) 和 t2(alive)
        for (int i = 1; i <= 20; i++) {
            session.getEffectManager().tick(1000L + i * 100L, 100);
        }

        // 只有 t2 被命中，t1(destroyed) 应被跳过
        assertEquals(List.of(92003L), rec.triggeredTargets);

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(t1.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(t2.getObjectId(), "end");
    }

    @Test
    @DisplayName("DIRECT：AffectBuilding=false 时应跳过建筑碰撞并继续命中后续合法目标")
    void directShouldSkipBuildingTargetsWhenAffectBuildingFalse() {
        Recording rec = new Recording(94L, "fly-direct-filter-building");
        BattleSession session = rec.session;

        GameUnit caster = mockUnit(94001L, 0, 0);
        when(caster.getDirectionX()).thenReturn((float) (1));
        when(caster.getDirectionY()).thenReturn((float) (0));
        when(caster.getDirectionZ()).thenReturn((float) (0));

        GameUnit building = mockUnit(94002L, 5, 0);
        when(building.getObjectType()).thenReturn(GameObjectType.BUILDING);

        GameUnit monster = mockUnit(94003L, 10, 0);
        when(monster.getObjectType()).thenReturn(GameObjectType.MONSTER);

        markEnemies(caster, building);
        markEnemies(caster, monster);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(building);
        session.getCapabilityBundle().registerUnit(monster);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(92094);
        cfg.setEffectType(EffectType.FLY);
        cfg.setTargetType(TargetType.ENEMY);
        cfg.setAffectBuilding(false);
        cfg.setAffectMonster(true);
        cfg.setFlyEmitType(FlyEmitType.DIRECT);
        cfg.setProjectileSpeed(10f);
        cfg.setProjectileCollideRadius(0.2f);
        cfg.setProjectilePenetrate(true);
        cfg.setRange(100);
        cfg.setHitNextEffectIds(List.of(90001));

        FlyEffect fly = new FlyEffect(cfg, caster, List.of(), 1000, QuerySupport.access(),
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO), new BattleMathService(BattleValueFactoryServices.DAO));
        fly.bindAccessFallback(QuerySupport.access());
        session.addEffect(fly, 1000);

        for (int i = 1; i <= 20; i++) {
            session.getEffectManager().tick(1000L + i * 100L, 100);
        }

        assertEquals(List.of(94003L), rec.triggeredTargets,
            "Fly 碰撞应跳过被 AffectBuilding 过滤掉的建筑，仅命中后续合法目标");

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(building.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(monster.getObjectId(), "end");
    }
}
