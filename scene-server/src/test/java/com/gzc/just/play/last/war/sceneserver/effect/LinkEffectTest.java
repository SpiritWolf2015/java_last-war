package com.gzc.just.play.last.war.sceneserver.effect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.any;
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
import com.gzc.just.play.last.war.sceneserver.battle.model.UnitMovementState;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccessImpl;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;

@DisplayName("LinkEffect最小闭环测试")
class LinkEffectTest {

    @Test
    @DisplayName("距离断开：触发linkBreakNextEffectIds")
    void breakTriggersBreakList() {
        BattleComponent component =
            BattleSessions.createComponent(6L, "link-test-break", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        List<List<Integer>> triggeredEffectIds = new CopyOnWriteArrayList<>();
        BattleEffectChainFacade facadeSpy = spy(session.getEffectChainFacade());
        doAnswer(invocation -> {
            triggeredEffectIds.add(invocation.getArgument(0));
            return null;
        }).when(facadeSpy).addEffectsFromCfg(any(), any(), any(), anyLong(),
            any(), any(), any(), any());
        ((BattleEffectChainAccessImpl) session.getCapabilityBundle().getEffectChain())
            .bindEffectChainFacade(facadeSpy);

        GameUnit caster = mock(GameUnit.class);
        when(caster.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(caster.getObjectId()).thenReturn(60001L);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        when(caster.isStunned()).thenReturn(false);
        when(caster.isSilenced()).thenReturn(false);

        when(caster.getPosX()).thenReturn((double) (0));
        when(caster.getPosY()).thenReturn((double) (0));
        when(caster.getPosZ()).thenReturn((double) (0));

        GameUnit target = mock(GameUnit.class);
        when(target.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(target.getObjectId()).thenReturn(60002L);
        when(target.isDead()).thenReturn(false);
        when(target.getPosX()).thenReturn((double) (10));
        when(target.getPosY()).thenReturn((double) (0));
        when(target.getPosZ()).thenReturn((double) (0));

        when(target.getMasterGuid()).thenReturn(0L);
        when(target.isDestroyed()).thenReturn(false);
        when(target.isActive()).thenReturn(true);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(target);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(94001);
        cfg.setEffectType(EffectType.LINK);
        cfg.setDuration(5000);
        cfg.setRange(3); // farthestDistance
        cfg.setLinkCanBeBreak(true);
        cfg.setLinkUseCasterPosAsStartPoint(false);
        cfg.setLinkBreakNextEffectIds(List.of(90011));
        cfg.setLinkFinishNextEffectIds(List.of(90022));

        LinkEffect link = new LinkEffect(cfg, caster, Collections.singletonList(target), 1000,
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO));
        session.addEffect(link, 1000);

        // 第一帧即因距离断开
        session.getEffectManager().tick(1100, 100);
        assertEquals(List.of(List.of(90011)), triggeredEffectIds);

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(target.getObjectId(), "end");
    }

    @Test
    @DisplayName("自然结束：触发linkFinishNextEffectIds")
    void finishTriggersFinishList() {
        BattleComponent component =
            BattleSessions.createComponent(7L, "link-test-finish", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        List<List<Integer>> triggeredEffectIds = new CopyOnWriteArrayList<>();
        BattleEffectChainFacade facadeSpy = spy(session.getEffectChainFacade());
        doAnswer(invocation -> {
            triggeredEffectIds.add(invocation.getArgument(0));
            return null;
        }).when(facadeSpy).addEffectsFromCfg(any(), any(), any(), anyLong(),
            any(), any(), any(), any());
        ((BattleEffectChainAccessImpl) session.getCapabilityBundle().getEffectChain())
            .bindEffectChainFacade(facadeSpy);

        GameUnit caster = mock(GameUnit.class);
        when(caster.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(caster.getObjectId()).thenReturn(70001L);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        when(caster.isStunned()).thenReturn(false);
        when(caster.isSilenced()).thenReturn(false);
        when(caster.isReliving()).thenReturn(false);

        when(caster.getPosX()).thenReturn((double) (0));
        when(caster.getPosY()).thenReturn((double) (0));
        when(caster.getPosZ()).thenReturn((double) (0));

        GameUnit target = mock(GameUnit.class);
        when(target.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(target.getObjectId()).thenReturn(70002L);
        when(target.isDead()).thenReturn(false);
        when(target.getPosX()).thenReturn((double) (1));
        when(target.getPosY()).thenReturn((double) (0));
        when(target.getPosZ()).thenReturn((double) (0));

        when(target.getMasterGuid()).thenReturn(0L);
        when(target.isDestroyed()).thenReturn(false);
        when(target.isActive()).thenReturn(true);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(target);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(94002);
        cfg.setEffectType(EffectType.LINK);
        cfg.setDuration(1000);
        cfg.setRange(5);
        cfg.setLinkCanBeBreak(true);
        cfg.setLinkUseCasterPosAsStartPoint(true);
        cfg.setLinkBreakNextEffectIds(List.of(90011));
        cfg.setLinkFinishNextEffectIds(List.of(90022));

        LinkEffect link = new LinkEffect(cfg, caster, Collections.singletonList(target), 1000,
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO));
        session.addEffect(link, 1000);

        // 未到期
        session.getEffectManager().tick(1500, 500);
        assertEquals(List.of(), triggeredEffectIds);

        // 到期自然结束
        session.getEffectManager().tick(2000, 500);
        assertEquals(List.of(List.of(90022)), triggeredEffectIds);

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(target.getObjectId(), "end");
    }

    @Test
    @DisplayName("可打断链路：UnderControl 状态应触发linkBreakNextEffectIds")
    void underControlShouldBreakLinkWhenCanBeBreak() {
        BattleComponent component =
            BattleSessions.createComponent(9L, "link-test-under-control", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        List<List<Integer>> triggeredEffectIds = new CopyOnWriteArrayList<>();
        BattleEffectChainFacade facadeSpy = spy(session.getEffectChainFacade());
        doAnswer(invocation -> {
            triggeredEffectIds.add(invocation.getArgument(0));
            return null;
        }).when(facadeSpy).addEffectsFromCfg(any(), any(), any(), anyLong(),
            any(), any(), any(), any());
        ((BattleEffectChainAccessImpl) session.getCapabilityBundle().getEffectChain())
            .bindEffectChainFacade(facadeSpy);

        GameUnit caster = mock(GameUnit.class);
        UnitMovementState movement = new UnitMovementState();
        movement.underControl = true;
        when(caster.getMovement()).thenReturn(movement);
        when(caster.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(caster.getObjectId()).thenReturn(90001L);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        when(caster.isStunned()).thenReturn(false);
        when(caster.isSilenced()).thenReturn(false);
        when(caster.isReliving()).thenReturn(false);

        when(caster.getPosX()).thenReturn((double) (0));
        when(caster.getPosY()).thenReturn((double) (0));
        when(caster.getPosZ()).thenReturn((double) (0));

        GameUnit target = mock(GameUnit.class);
        when(target.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(target.getObjectId()).thenReturn(90002L);
        when(target.isDead()).thenReturn(false);
        when(target.getPosX()).thenReturn((double) (1));
        when(target.getPosY()).thenReturn((double) (0));
        when(target.getPosZ()).thenReturn((double) (0));

        when(target.getMasterGuid()).thenReturn(0L);
        when(target.isDestroyed()).thenReturn(false);
        when(target.isActive()).thenReturn(true);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(target);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(94003);
        cfg.setEffectType(EffectType.LINK);
        cfg.setDuration(5000);
        cfg.setRange(50);
        cfg.setLinkCanBeBreak(true);
        cfg.setLinkUseCasterPosAsStartPoint(true);
        cfg.setLinkBreakNextEffectIds(List.of(90011));
        cfg.setLinkFinishNextEffectIds(List.of(90022));

        LinkEffect link = new LinkEffect(cfg, caster, Collections.singletonList(target), 1000,
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO));
        session.addEffect(link, 1000);

        session.getEffectManager().tick(1100, 100);
        assertEquals(List.of(List.of(90011)), triggeredEffectIds);

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(target.getObjectId(), "end");
    }

    @Test
    @DisplayName("不可打断链路：UnderControl + linkCanBeBreak=false 时不应提前断开")
    void underControlShouldNotBreakLinkWhenCannotBeBreak() {
        BattleComponent component =
            BattleSessions.createComponent(10L, "link-test-not-breakable", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        List<List<Integer>> triggeredEffectIds = new CopyOnWriteArrayList<>();
        BattleEffectChainFacade facadeSpy = spy(session.getEffectChainFacade());
        doAnswer(invocation -> {
            triggeredEffectIds.add(invocation.getArgument(0));
            return null;
        }).when(facadeSpy).addEffectsFromCfg(any(), any(), any(), anyLong(),
            any(), any(), any(), any());
        ((BattleEffectChainAccessImpl) session.getCapabilityBundle().getEffectChain())
            .bindEffectChainFacade(facadeSpy);

        GameUnit caster = mock(GameUnit.class);
        when(caster.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(caster.getObjectId()).thenReturn(100001L);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        when(caster.isStunned()).thenReturn(false);
        when(caster.isSilenced()).thenReturn(false);
        when(caster.isReliving()).thenReturn(false);

        when(caster.getPosX()).thenReturn((double) (0));
        when(caster.getPosY()).thenReturn((double) (0));
        when(caster.getPosZ()).thenReturn((double) (0));

        GameUnit target = mock(GameUnit.class);
        when(target.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(target.getObjectId()).thenReturn(100002L);
        when(target.isDead()).thenReturn(false);
        when(target.getPosX()).thenReturn((double) (1));
        when(target.getPosY()).thenReturn((double) (0));
        when(target.getPosZ()).thenReturn((double) (0));

        when(target.getMasterGuid()).thenReturn(0L);
        when(target.isDestroyed()).thenReturn(false);
        when(target.isActive()).thenReturn(true);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(target);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(94004);
        cfg.setEffectType(EffectType.LINK);
        cfg.setDuration(1000);
        cfg.setRange(50);
        cfg.setLinkCanBeBreak(false);
        cfg.setLinkUseCasterPosAsStartPoint(true);
        cfg.setLinkBreakNextEffectIds(List.of(90011));
        cfg.setLinkFinishNextEffectIds(List.of(90022));

        LinkEffect link = new LinkEffect(cfg, caster, Collections.singletonList(target), 1000,
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO));
        session.addEffect(link, 1000);

        session.getEffectManager().tick(1100, 100);
        assertTrue(link.isActive(), "linkCanBeBreak=false 时，被控不应提前断开 link");
        assertEquals(List.of(), triggeredEffectIds, "不可打断链路不应误触发 break 后继链");

        session.getEffectManager().tick(2000, 900);
        assertEquals(List.of(List.of(90022)), triggeredEffectIds, "链路应在持续时间结束后按 finish 路径收尾");

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(target.getObjectId(), "end");
    }

    @Test
    @DisplayName("活跃沉默：isSilenced=true 应打断 link")
    void silencedShouldBreakLink() {
        BattleComponent component =
            BattleSessions.createComponent(11L, "link-test-silenced", SceneBattleType.MATCH);
        BattleSession session = component.battleSession();
        List<List<Integer>> triggeredEffectIds = new CopyOnWriteArrayList<>();
        BattleEffectChainFacade facadeSpy = spy(session.getEffectChainFacade());
        doAnswer(invocation -> {
            triggeredEffectIds.add(invocation.getArgument(0));
            return null;
        }).when(facadeSpy).addEffectsFromCfg(any(), any(), any(), anyLong(),
            any(), any(), any(), any());
        ((BattleEffectChainAccessImpl) session.getCapabilityBundle().getEffectChain())
            .bindEffectChainFacade(facadeSpy);

        GameUnit caster = mock(GameUnit.class);
        when(caster.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(caster.getObjectId()).thenReturn(110001L);
        when(caster.getMasterGuid()).thenReturn(0L);
        when(caster.isDead()).thenReturn(false);
        when(caster.isDestroyed()).thenReturn(false);
        when(caster.isActive()).thenReturn(true);
        when(caster.isStunned()).thenReturn(false);
        when(caster.isSilenced()).thenReturn(true);
        when(caster.isReliving()).thenReturn(false);

        when(caster.getPosX()).thenReturn((double) (0));
        when(caster.getPosY()).thenReturn((double) (0));
        when(caster.getPosZ()).thenReturn((double) (0));

        GameUnit target = mock(GameUnit.class);
        when(target.getBattleSession()).thenReturn(session.getCapabilityBundle());
        when(target.getObjectId()).thenReturn(110002L);
        when(target.isDead()).thenReturn(false);
        when(target.getPosX()).thenReturn((double) (1));
        when(target.getPosY()).thenReturn((double) (0));
        when(target.getPosZ()).thenReturn((double) (0));

        when(target.getMasterGuid()).thenReturn(0L);
        when(target.isDestroyed()).thenReturn(false);
        when(target.isActive()).thenReturn(true);

        session.getCapabilityBundle().registerUnit(caster);
        session.getCapabilityBundle().registerUnit(target);

        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(94005);
        cfg.setEffectType(EffectType.LINK);
        cfg.setDuration(5000);
        cfg.setRange(50);
        cfg.setLinkCanBeBreak(true);
        cfg.setLinkUseCasterPosAsStartPoint(true);
        cfg.setLinkBreakNextEffectIds(List.of(90011));
        cfg.setLinkFinishNextEffectIds(List.of(90022));

        LinkEffect link = new LinkEffect(cfg, caster, Collections.singletonList(target), 1000,
            new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
                BattleValueFactoryServices.DAO));
        session.addEffect(link, 1000);

        session.getEffectManager().tick(1100, 100);
        assertFalse(link.isActive(), "活跃沉默应触发 link break");
        assertEquals(List.of(List.of(90011)), triggeredEffectIds, "活跃沉默应走 break 后继链");

        session.getCapabilityBundle().unregisterUnit(caster.getObjectId(), "end");
        session.getCapabilityBundle().unregisterUnit(target.getObjectId(), "end");
    }

}
