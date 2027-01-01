package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.buff.BuffInstance;
import com.gzc.just.play.last.war.sceneserver.config.BuffType;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.config.EffectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.sight.object.BuffSightObject;

@DisplayName("视野 ChildSightObject：Buff 快照同步测试")
class SightBuffSyncTest {

    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed,
            BattleSession session) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed,
                session.getCapabilityBundle());
        }

    }

    private static EffectConfig newBuffCfg(int effectId, int durationMs) {
        EffectConfig cfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        cfg.setEffectId(effectId);
        cfg.setSkillModelBufCfg(true);
        cfg.setEffectName("buff#" + effectId);
        cfg.setEffectType(EffectType.BUFF);
        cfg.setDuration(durationMs);
        cfg.setBuffType(BuffType.ATTACK_BOOST);
        cfg.setBaseValue(1);
        return cfg;
    }

    @Test
    @DisplayName("Buff 应注册为显式 child sight object，并在移除后同步清理")
    void buffShouldRegisterAsSightChildObjectAndCleanupOnRemove() {
        BattleSession session = BattleSessions.create(0L, "buff-child-object");
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> true);

        long ownerGuid = 9001L;
        long ownerPlayerGuid = 901L;
        TestGameUnit owner =
            new TestGameUnit(ownerGuid, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10, session);
        QuerySupport.unitQuery().getCombatAccess(owner).initialize(owner);
        owner.setVisible(true);
        owner.setActive(true);
        owner.setPosX(0);
        owner.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(ownerPlayerGuid, ownerGuid);
        session.getCapabilityBundle().registerUnit(owner);

        EffectConfig buffCfg = newBuffCfg(7011, 10_000);
        long nowMillis = 1000L;
        assertTrue(QuerySupport.unitQuery().getBuffManager(owner).addBuff(buffCfg, owner, nowMillis));

        BuffInstance buff = QuerySupport.unitQuery().getBuffManager(owner).getAllBuffs().iterator().next();
        boolean registered = session.getCapabilityBundle().getSightSystem().getSightObjectRegistry()
            .snapshotObjectGuids().stream()
            .map(guid -> session.getCapabilityBundle().getSightSystem().getSightObjectRegistry()
                .getObject(guid != null ? guid : 0L))
            .filter(BuffSightObject.class::isInstance)
            .map(BuffSightObject.class::cast)
            .anyMatch(obj -> obj.getBuffId() == buff.getBuffId() && obj.getEffectId() == 7011
                && obj.getParentObjGuid() == ownerGuid);

        assertTrue(registered, "Buff 应注册为显式 BuffSightObject");

        assertTrue(QuerySupport.unitQuery().getBuffManager(owner).removeBuff(buff.getBuffId(), nowMillis + 500));

        boolean stillRegistered = session.getCapabilityBundle().getSightSystem().getSightObjectRegistry()
            .snapshotObjectGuids().stream()
            .map(guid -> session.getCapabilityBundle().getSightSystem().getSightObjectRegistry()
                .getObject(guid != null ? guid : 0L))
            .filter(BuffSightObject.class::isInstance)
            .map(BuffSightObject.class::cast)
            .anyMatch(obj -> obj.getBuffId() == buff.getBuffId());

        assertFalse(stillRegistered, "Buff 移除后对应的 BuffSightObject 也应从 registry 清理");

        session.getCapabilityBundle().unregisterUnit(ownerGuid, "test");
    }

    @Test
    @DisplayName("目标进入视野时，应补发其当前 buff 列表；离开视野时应发送移除")
    void shouldSyncBuffSnapshotOnAppearAndDisappear() throws Exception {
        BattleSession session = BattleSessions.create(1L, "test");

        long playerGuid = 101L;
        long heroGuid = 1001L;
        long targetGuid = 2001L;

        Map<Long, List<GSToGC.BuffEffect>> received = new HashMap<>();

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelBufEffect_VALUE) {
                try {
                    GSToGC.BuffEffect msg = GSToGC.BuffEffect.parseFrom(payload);
                    received.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            return true;
        });

        // 观察者英雄
        TestGameUnit hero =
            new TestGameUnit(heroGuid, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10, session);
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);
        hero.setVisible(true);
        hero.setActive(true);
        hero.setPosX(0);
        hero.setPosZ(0);

        // 目标英雄
        TestGameUnit target =
            new TestGameUnit(targetGuid, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10, session);
        QuerySupport.unitQuery().getCombatAccess(target).initialize(target);
        target.setVisible(true);
        target.setActive(true);
        target.setPosX(10);
        target.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(target);

        // 先给 target 挂一个 buff（此时还没跑视野 tick，玩家“尚未 Appear 到该单位”）
        EffectConfig buffCfg = newBuffCfg(7001, 10_000);
        long t0 = 1000;
        assertTrue(QuerySupport.unitQuery().getBuffManager(target).addBuff(buffCfg, hero, t0));

        // 跑一次视野 tick：触发 target Appear，并补发 buff 快照
        session.getCapabilityBundle().getSightSystem().tick(t0,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        List<GSToGC.BuffEffect> msgs = received.get(playerGuid);
        assertNotNull(msgs);

        GSToGC.BuffEffect addMsg = msgs.stream()
            .filter(m -> m.getEffectid() == 7001
                && m.getTarguid() == targetGuid
                && m.getState() == 0)
            .findFirst()
            .orElse(null);
        assertNotNull(addMsg, "Expect BUFF add snapshot sent on appear");
        assertEquals(10_000, addMsg.getTime(), "BuffEffect.time 应按 remainingMs 下发给迟到 watcher");

        // 移出视野：把 hero 拉远
        received.clear();
        hero.setPosX(10000);
        hero.setPosZ(0);

        long t1 = 1600;

        session.getCapabilityBundle().getSightSystem().tick(t1,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        List<GSToGC.BuffEffect> msgs2 = received.get(playerGuid);
        assertNotNull(msgs2);

        boolean hasRemove = msgs2.stream().anyMatch(m -> m.getEffectid() == 7001
            && m.getTarguid() == targetGuid
            && m.getState() == 1);
        assertTrue(hasRemove, "Expect BUFF remove sent on disappear");
    }

    @Test
    @DisplayName("非 SkillModelBufCfg 的 EffectConfig 不应下发 BuffEffect（对齐 C++ CSSSkillEffect_Buf）")
    void shouldNotSendBuffEffectForNonBufModelConfig() throws Exception {
        BattleSession session = BattleSessions.create(2L, "non-buf-model");

        long playerGuid = 101L;
        long heroGuid = 1001L;
        long targetGuid = 2001L;

        Map<Long, List<GSToGC.BuffEffect>> received = new HashMap<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelBufEffect_VALUE) {
                try {
                    GSToGC.BuffEffect msg = GSToGC.BuffEffect.parseFrom(payload);
                    received.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            return true;
        });

        TestGameUnit hero =
            new TestGameUnit(heroGuid, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10, session);
        QuerySupport.unitQuery().getCombatAccess(hero).initialize(hero);
        hero.setVisible(true);
        hero.setActive(true);
        hero.setPosX(0);
        hero.setPosZ(0);

        TestGameUnit target =
            new TestGameUnit(targetGuid, GameObjectType.HERO, GameObjectCamp.CAMP_2, 1000, 200, 10, 10, 10, session);
        QuerySupport.unitQuery().getCombatAccess(target).initialize(target);
        target.setVisible(true);
        target.setActive(true);
        target.setPosX(10);
        target.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroGuid);
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().registerUnit(target);

        // 模拟 applyEffectCateToConfig 把 SkillModelAccountCfg 落到 EffectType.BUFF 的情形
        EffectConfig nonBufCfg = new EffectConfig(new CampRelationService(new ProcessGameObjectCampQueryDao()),
            new BattleUnitImpactService());
        nonBufCfg.setEffectId(91001);
        nonBufCfg.setEffectName("SkillModelAccount#91001");
        nonBufCfg.setEffectType(EffectType.BUFF);
        nonBufCfg.setBuffType(BuffType.ATTACK_BOOST);
        nonBufCfg.setBaseValue(1);
        nonBufCfg.setDuration(10_000);
        assertTrue(QuerySupport.unitQuery().getBuffManager(target).addBuff(nonBufCfg, hero, 1000));

        session.getCapabilityBundle().getSightSystem().tick(1000,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        List<GSToGC.BuffEffect> msgs = received.get(playerGuid);
        assertTrue(msgs == null || msgs.stream().noneMatch(m -> m.getEffectid() == 91001),
            "非 Buf 模型的 skillModelID 不在客户端 SkillCfg_buff.xml 里，不应下发 BuffEffect");
    }
}
