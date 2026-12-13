package com.gzc.just.play.last.war.sceneserver.passive;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessions;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveSkillConfigService;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.sight.api.SightContext;
import com.gzc.just.play.last.war.sceneserver.sight.object.PassiveSightObject;

/**
 * 被动技能 ChildSightObject 视野快照补发回归测试。
 * <p>
 * 对齐 C++ {@code CSSPassiveSkill::OnAppearInSight / OnDisappearInSight}：
 * <ul>
 *   <li>新 watcher 进入 unit 视野时，应收到该 unit 身上所有 hasStartEffect=true 被动的
 *       {@code NotifyPassitiveSkillLoad(82)} 补发</li>
 *   <li>unit 离开 watcher 视野时，应收到 {@code NotifyPassitiveSkillUnLoad(83)} 补发</li>
 *   <li>hasStartEffect=false 的被动技能不参与视野快照补发</li>
 * </ul>
 *
 * @see PassiveSkillInstance#onAdd(long)
 * @see PassiveSightObject#onAppearInSight(long, SightContext)
 */
@DisplayName("被动技能 ChildSight 视野快照补发")
class PassiveSkillSightSnapshotTest {

    private static final int PASSIVE_ID_WITH_START_EFFECT = 6001;

    private static final int PASSIVE_ID_WITHOUT_START_EFFECT = 6002;

    private static final int PASSIVE_ID_WITH_START_EFFECT_2 = 6003;

    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId, GameObjectType objectType, GameObjectCamp camp,
            int maxHealth, int maxMana, double attack, double defense, double speed) {
            super(objectId, objectType, camp, maxHealth, maxMana, attack, defense, speed);
        }

        public boolean isHero() {
            return getObjectType() == GameObjectType.HERO;
        }

        public boolean isNPC() {
            GameObjectType t = getObjectType();
            return t == GameObjectType.MONSTER || t == GameObjectType.NPC || t == GameObjectType.BUILDING;
        }

        public boolean isSoldier() {
            return getObjectType() == GameObjectType.SOLDIER;
        }
    }

    // 注：被动配置改为进程级单例（Spring bean）后随 session 走，测试间不需要清理全局实例

    /** 注册到指定 session 持有的被动配置（容器场景由 BattleSessionRuntimeFactory 注入）。 */
    private void registerPassiveConfig(BattleSession session, int passiveSkillId, boolean hasStartEffect) {
        PassiveSkillConfig cfg = new PassiveSkillConfig();
        cfg.setPassiveSkillId(passiveSkillId);
        cfg.setHasStartEffect(hasStartEffect);
        new PassiveSkillConfigService().addTriggerType(cfg, PassiveSkillTriggerType.ATTACKED);
        session.getCapabilityBundle().getPassiveSkillConfig().register(cfg);
    }

    private List<PassiveSightObject> snapshotPassiveSightObjects(BattleSession session, long ownerGuid) {
        List<PassiveSightObject> result = new ArrayList<>();
        if (session == null || ownerGuid <= 0) {
            return result;
        }
        var registry = session.getCapabilityBundle().getSightSystem().getSightObjectRegistry();
        for (Long objGuid : registry.snapshotObjectGuids()) {
            long sightGuid = objGuid != null ? objGuid : 0L;
            if (sightGuid <= 0) {
                continue;
            }
            var sightObject = registry.getObject(sightGuid);
            if (!(sightObject instanceof PassiveSightObject passiveSightObject)) {
                continue;
            }
            if (passiveSightObject.getParentObjGuid() != ownerGuid) {
                continue;
            }
            result.add(passiveSightObject);
        }
        return result;
    }

    // ==================== 补发场景测试 ====================

    @Test
    @DisplayName("新 watcher 进入视野时，应收到 unit 身上已有 hasStartEffect=true 被动的 Load 补发")
    void newWatcherShouldReceivePassiveSkillLoadSnapshot() throws Exception {
        BattleSession session = BattleSessions.create(10L, "passive-snapshot-appear");

        registerPassiveConfig(session, PASSIVE_ID_WITH_START_EFFECT, true);

        long watcherPlayerGuid = 301L;
        long watcherHeroGuid = 3001L;
        long unitOwnerPlayerGuid = 302L;
        long unitOwnerGuid = 3002L;

        // 收集定向发送的消息
        Map<Long, List<GSToGC.NotifyPassitiveSkillLoad>> loads = new HashMap<>();
        Map<Long, List<GSToGC.NotifyPassitiveSkillUnLoad>> unloads = new HashMap<>();

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            try {
                if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillLoad_VALUE) {
                    GSToGC.NotifyPassitiveSkillLoad msg = GSToGC.NotifyPassitiveSkillLoad.parseFrom(payload);
                    loads.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } else if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillUnload_VALUE) {
                    GSToGC.NotifyPassitiveSkillUnLoad msg = GSToGC.NotifyPassitiveSkillUnLoad.parseFrom(payload);
                    unloads.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return true;
        });

        // 创建 unit owner（先进场，带被动技能）
        TestGameUnit unitOwner = new TestGameUnit(unitOwnerGuid, GameObjectType.HERO, GameObjectCamp.CAMP_2,
            1000, 200, 10, 10, 10);
        new GameUnitQueryService().getCombatAccess(unitOwner).initialize(unitOwner);
        unitOwner.setVisible(true);
        unitOwner.setActive(true);
        unitOwner.setPosX(10);
        unitOwner.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(unitOwnerPlayerGuid, unitOwnerGuid);
        session.getCapabilityBundle().registerUnit(unitOwner);

        // 给 unitOwner 挂载 hasStartEffect=true 的被动技能
        PassiveSkillManager pm = session.getPassiveSkillManager();
        long uid = pm.addPassiveSkill(unitOwner, PASSIVE_ID_WITH_START_EFFECT);
        assertTrue(uid > 0, "addPassiveSkill 应返回有效 uniqueId");

        // 清除 onAdd 时产生的一次性广播消息
        loads.clear();
        unloads.clear();

        // 创建 watcher hero（迟到进场）
        TestGameUnit watcherHero = new TestGameUnit(watcherHeroGuid, GameObjectType.HERO, GameObjectCamp.CAMP_1,
            1000, 200, 10, 10, 10);
        new GameUnitQueryService().getCombatAccess(watcherHero).initialize(watcherHero);
        watcherHero.setVisible(true);
        watcherHero.setActive(true);
        watcherHero.setPosX(10); // 与 unitOwner 位置接近，能看到
        watcherHero.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(watcherPlayerGuid, watcherHeroGuid);
        session.getCapabilityBundle().registerUnit(watcherHero);

        // tick 触发视野计算：新 watcher 应看到 unitOwner，并通过 sendAppear 补发被动技能快照
        session.getCapabilityBundle().getSightSystem().tick(1000,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        // 验证：watcherPlayerGuid 应收到 NotifyPassitiveSkillLoad 补发
        List<GSToGC.NotifyPassitiveSkillLoad> receivedLoads = loads.get(watcherPlayerGuid);
        assertNotNull(receivedLoads, "新 watcher 进入视野时应收到已有被动技能的 Load 补发");
        assertEquals(1, receivedLoads.size(), "应恰好收到 1 条 Load 消息");

        GSToGC.NotifyPassitiveSkillLoad msg = receivedLoads.get(0);
        assertEquals(unitOwnerGuid, msg.getGuid(), "Load 消息的 guid 应为 unit owner");
        assertEquals(PASSIVE_ID_WITH_START_EFFECT, msg.getSkillid(), "Load 消息的 skillId 应匹配");
        assertEquals((int) uid, msg.getUniqueid(), "Load 消息的 uniqueId 应匹配");

        session.getCapabilityBundle().unregisterUnit(watcherHeroGuid, "test");
        session.getCapabilityBundle().unregisterUnit(unitOwnerGuid, "test");
    }

    @Test
    @DisplayName("unit 离开 watcher 视野时，应收到被动技能 UnLoad 补发")
    void unitLeavingSightShouldSendPassiveSkillUnloadToWatcher() throws Exception {
        BattleSession session = BattleSessions.create(11L, "passive-snapshot-disappear");

        registerPassiveConfig(session, PASSIVE_ID_WITH_START_EFFECT, true);

        long watcherPlayerGuid = 401L;
        long watcherHeroGuid = 4001L;
        long unitOwnerPlayerGuid = 402L;
        long unitOwnerGuid = 4002L;

        Map<Long, List<GSToGC.NotifyPassitiveSkillLoad>> loads = new HashMap<>();
        Map<Long, List<GSToGC.NotifyPassitiveSkillUnLoad>> unloads = new HashMap<>();

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            try {
                if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillLoad_VALUE) {
                    GSToGC.NotifyPassitiveSkillLoad msg = GSToGC.NotifyPassitiveSkillLoad.parseFrom(payload);
                    loads.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } else if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillUnload_VALUE) {
                    GSToGC.NotifyPassitiveSkillUnLoad msg = GSToGC.NotifyPassitiveSkillUnLoad.parseFrom(payload);
                    unloads.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return true;
        });

        // 双方初始位置接近（互相可见）
        TestGameUnit watcherHero = new TestGameUnit(watcherHeroGuid, GameObjectType.HERO, GameObjectCamp.CAMP_1,
            1000, 200, 10, 10, 10);
        new GameUnitQueryService().getCombatAccess(watcherHero).initialize(watcherHero);
        watcherHero.setVisible(true);
        watcherHero.setActive(true);
        watcherHero.setPosX(0);
        watcherHero.setPosZ(0);

        TestGameUnit unitOwner = new TestGameUnit(unitOwnerGuid, GameObjectType.HERO, GameObjectCamp.CAMP_2,
            1000, 200, 10, 10, 10);
        new GameUnitQueryService().getCombatAccess(unitOwner).initialize(unitOwner);
        unitOwner.setVisible(true);
        unitOwner.setActive(true);
        unitOwner.setPosX(10);
        unitOwner.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(watcherPlayerGuid, watcherHeroGuid);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(unitOwnerPlayerGuid, unitOwnerGuid);
        session.getCapabilityBundle().registerUnit(watcherHero);
        session.getCapabilityBundle().registerUnit(unitOwner);

        // 挂载被动技能
        PassiveSkillManager pm = session.getPassiveSkillManager();
        long uid = pm.addPassiveSkill(unitOwner, PASSIVE_ID_WITH_START_EFFECT);
        assertTrue(uid > 0);

        // 初始 tick：建立可见性（watcher 看到 unitOwner + 收到 Load 补发）
        session.getCapabilityBundle().getSightSystem().tick(1000,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        // 清除所有已有消息
        loads.clear();
        unloads.clear();

        // unitOwner 移动到很远的位置（离开 watcher 视野）
        unitOwner.setPosX(10_000);

        // tick 触发视野更新：unitOwner 应离开 watcher 视野
        session.getCapabilityBundle().getSightSystem().tick(2000,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        // 验证：watcherPlayerGuid 应收到 NotifyPassitiveSkillUnLoad
        List<GSToGC.NotifyPassitiveSkillUnLoad> receivedUnloads = unloads.get(watcherPlayerGuid);
        assertNotNull(receivedUnloads, "unit 离开视野时应收到被动技能 UnLoad 补发");
        assertEquals(1, receivedUnloads.size(), "应恰好收到 1 条 UnLoad 消息");

        GSToGC.NotifyPassitiveSkillUnLoad unloadMsg = receivedUnloads.get(0);
        assertEquals(unitOwnerGuid, unloadMsg.getGuid(), "UnLoad 消息的 guid 应为 unit owner");
        assertEquals(PASSIVE_ID_WITH_START_EFFECT, unloadMsg.getSkillid(), "UnLoad 消息的 skillId 应匹配");
        assertEquals((int) uid, unloadMsg.getUniqueid(), "UnLoad 消息的 uniqueId 应匹配");

        session.getCapabilityBundle().unregisterUnit(watcherHeroGuid, "test");
        session.getCapabilityBundle().unregisterUnit(unitOwnerGuid, "test");
    }

    @Test
    @DisplayName("hasStartEffect=false 的被动技能不参与视野快照补发")
    void noStartEffectPassiveShouldNotBeSentInSnapshot() throws Exception {
        BattleSession session = BattleSessions.create(12L, "passive-snapshot-noeffect");

        registerPassiveConfig(session, PASSIVE_ID_WITHOUT_START_EFFECT, false);

        long watcherPlayerGuid = 501L;
        long watcherHeroGuid = 5001L;
        long unitOwnerPlayerGuid = 502L;
        long unitOwnerGuid = 5002L;

        Map<Long, List<GSToGC.NotifyPassitiveSkillLoad>> loads = new HashMap<>();

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            try {
                if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillLoad_VALUE) {
                    GSToGC.NotifyPassitiveSkillLoad msg = GSToGC.NotifyPassitiveSkillLoad.parseFrom(payload);
                    loads.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return true;
        });

        // unitOwner 带 hasStartEffect=false 的被动
        TestGameUnit unitOwner = new TestGameUnit(unitOwnerGuid, GameObjectType.HERO, GameObjectCamp.CAMP_2,
            1000, 200, 10, 10, 10);
        new GameUnitQueryService().getCombatAccess(unitOwner).initialize(unitOwner);
        unitOwner.setVisible(true);
        unitOwner.setActive(true);
        unitOwner.setPosX(10);
        unitOwner.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(unitOwnerPlayerGuid, unitOwnerGuid);
        session.getCapabilityBundle().registerUnit(unitOwner);

        PassiveSkillManager pm = session.getPassiveSkillManager();
        pm.addPassiveSkill(unitOwner, PASSIVE_ID_WITHOUT_START_EFFECT);

        loads.clear();

        // watcher 迟到进场
        TestGameUnit watcherHero = new TestGameUnit(watcherHeroGuid, GameObjectType.HERO, GameObjectCamp.CAMP_1,
            1000, 200, 10, 10, 10);
        new GameUnitQueryService().getCombatAccess(watcherHero).initialize(watcherHero);
        watcherHero.setVisible(true);
        watcherHero.setActive(true);
        watcherHero.setPosX(10);
        watcherHero.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(watcherPlayerGuid, watcherHeroGuid);
        session.getCapabilityBundle().registerUnit(watcherHero);

        // tick 触发视野计算
        session.getCapabilityBundle().getSightSystem().tick(1000,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        // 验证：不应收到任何 Load 补发
        List<GSToGC.NotifyPassitiveSkillLoad> receivedLoads = loads.get(watcherPlayerGuid);
        assertNull(receivedLoads, "hasStartEffect=false 的被动技能不应参与视野快照补发");

        session.getCapabilityBundle().unregisterUnit(watcherHeroGuid, "test");
        session.getCapabilityBundle().unregisterUnit(unitOwnerGuid, "test");
    }

    @Test
    @DisplayName("同一 unit 身上多个 hasStartEffect=true 被动，新 watcher 应全部收到 Load 补发")
    void multiplePassivesShouldAllBeSentInSnapshot() throws Exception {
        BattleSession session = BattleSessions.create(13L, "passive-snapshot-multi");
        registerPassiveConfig(session, PASSIVE_ID_WITH_START_EFFECT, true);

        registerPassiveConfig(session, PASSIVE_ID_WITH_START_EFFECT_2, true);

        long watcherPlayerGuid = 601L;
        long watcherHeroGuid = 6001L;
        long unitOwnerPlayerGuid = 602L;
        long unitOwnerGuid = 6002L;

        Map<Long, List<GSToGC.NotifyPassitiveSkillLoad>> loads = new HashMap<>();

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            try {
                if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyPassitiveSkillLoad_VALUE) {
                    GSToGC.NotifyPassitiveSkillLoad msg = GSToGC.NotifyPassitiveSkillLoad.parseFrom(payload);
                    loads.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return true;
        });

        TestGameUnit unitOwner = new TestGameUnit(unitOwnerGuid, GameObjectType.HERO, GameObjectCamp.CAMP_2,
            1000, 200, 10, 10, 10);
        new GameUnitQueryService().getCombatAccess(unitOwner).initialize(unitOwner);
        unitOwner.setVisible(true);
        unitOwner.setActive(true);
        unitOwner.setPosX(10);
        unitOwner.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(unitOwnerPlayerGuid, unitOwnerGuid);
        session.getCapabilityBundle().registerUnit(unitOwner);

        // 挂载 2 个 hasStartEffect=true 的被动
        PassiveSkillManager pm = session.getPassiveSkillManager();
        long uid1 = pm.addPassiveSkill(unitOwner, PASSIVE_ID_WITH_START_EFFECT);
        long uid2 = pm.addPassiveSkill(unitOwner, PASSIVE_ID_WITH_START_EFFECT_2);
        assertTrue(uid1 > 0 && uid2 > 0);

        loads.clear();

        // watcher 迟到进场
        TestGameUnit watcherHero = new TestGameUnit(watcherHeroGuid, GameObjectType.HERO, GameObjectCamp.CAMP_1,
            1000, 200, 10, 10, 10);
        new GameUnitQueryService().getCombatAccess(watcherHero).initialize(watcherHero);
        watcherHero.setVisible(true);
        watcherHero.setActive(true);
        watcherHero.setPosX(10);
        watcherHero.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(watcherPlayerGuid, watcherHeroGuid);
        session.getCapabilityBundle().registerUnit(watcherHero);

        session.getCapabilityBundle().getSightSystem().tick(1000,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        // 验证：应收到 2 条 Load 补发
        List<GSToGC.NotifyPassitiveSkillLoad> receivedLoads = loads.get(watcherPlayerGuid);
        assertNotNull(receivedLoads, "新 watcher 应收到多个被动的 Load 补发");
        assertEquals(2, receivedLoads.size(), "应收到 2 条 Load 消息（2 个不同被动）");

        // 验证不同的 skillId
        Set<Integer> skillIds = new HashSet<>();
        for (GSToGC.NotifyPassitiveSkillLoad m : receivedLoads) {
            skillIds.add(m.getSkillid());
            assertEquals(unitOwnerGuid, m.getGuid(), "每条 Load 消息的 guid 都应指向 unit owner");
        }
        assertTrue(skillIds.contains(PASSIVE_ID_WITH_START_EFFECT), "应包含第一个被动的 skillId");
        assertTrue(skillIds.contains(PASSIVE_ID_WITH_START_EFFECT_2), "应包含第二个被动的 skillId");

        session.getCapabilityBundle().unregisterUnit(watcherHeroGuid, "test");
        session.getCapabilityBundle().unregisterUnit(unitOwnerGuid, "test");
    }

    // ==================== PassiveSightObject registry 单元测试 ====================

    @Test
    @DisplayName("snapshotPassiveSightObjects：只返回 owner 身上 hasStartEffect=true 的 PassiveSightObject")
    void snapshotPassiveSightObjectsShouldFilterByOwnerAndStartEffect() {
        BattleSession session = BattleSessions.create(14L, "passive-query-test");
        registerPassiveConfig(session, PASSIVE_ID_WITH_START_EFFECT, true);

        registerPassiveConfig(session, PASSIVE_ID_WITHOUT_START_EFFECT, false);

        long ownerGuid = 7001L;

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> true);

        TestGameUnit owner = new TestGameUnit(ownerGuid, GameObjectType.HERO, GameObjectCamp.CAMP_1,
            1000, 200, 10, 10, 10);
        new GameUnitQueryService().getCombatAccess(owner).initialize(owner);
        owner.setVisible(true);
        owner.setActive(true);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(701L, ownerGuid);
        session.getCapabilityBundle().registerUnit(owner);

        PassiveSkillManager pm = session.getPassiveSkillManager();
        long uid1 = pm.addPassiveSkill(owner, PASSIVE_ID_WITH_START_EFFECT);
        long uid2 = pm.addPassiveSkill(owner, PASSIVE_ID_WITHOUT_START_EFFECT);
        assertTrue(uid1 > 0 && uid2 > 0);

        List<PassiveSightObject> result = snapshotPassiveSightObjects(session, ownerGuid);
        assertEquals(1, result.size(), "应只返回 1 个 hasStartEffect=true 的被动 sight object");
        PassiveSightObject passiveSightObject = result.get(0);
        assertEquals(uid1, passiveSightObject.getPassiveUniqueId(), "返回的应是 hasStartEffect=true 的那个被动");
        assertEquals(PASSIVE_ID_WITH_START_EFFECT, passiveSightObject.getPassiveSkillId());
        assertEquals(ownerGuid, passiveSightObject.getParentObjGuid());

        List<PassiveSightObject> empty = snapshotPassiveSightObjects(session, 99999L);
        assertTrue(empty.isEmpty(), "不相关 owner 应返回空列表");

        List<PassiveSightObject> invalidOwner = snapshotPassiveSightObjects(session, 0L);
        assertTrue(invalidOwner.isEmpty(), "ownerObjGuid=0 应返回空列表");

        session.getCapabilityBundle().unregisterUnit(ownerGuid, "test");
    }

    @Test
    @DisplayName("snapshotPassiveSightObjects：被动被删除后不再返回对应 PassiveSightObject")
    void removedPassiveShouldNotAppearInRegistrySnapshot() {
        BattleSession session = BattleSessions.create(15L, "passive-remove-query");

        registerPassiveConfig(session, PASSIVE_ID_WITH_START_EFFECT, true);

        long ownerGuid = 8001L;

        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> true);

        TestGameUnit owner = new TestGameUnit(ownerGuid, GameObjectType.HERO, GameObjectCamp.CAMP_1,
            1000, 200, 10, 10, 10);
        new GameUnitQueryService().getCombatAccess(owner).initialize(owner);
        owner.setVisible(true);
        owner.setActive(true);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(801L, ownerGuid);
        session.getCapabilityBundle().registerUnit(owner);

        PassiveSkillManager pm = session.getPassiveSkillManager();
        long uid = pm.addPassiveSkill(owner, PASSIVE_ID_WITH_START_EFFECT);
        assertTrue(uid > 0);

        assertEquals(1, snapshotPassiveSightObjects(session, ownerGuid).size());

        pm.removePassiveSkill(uid);
        pm.tick(2000, 100);

        List<PassiveSightObject> afterRemove = snapshotPassiveSightObjects(session, ownerGuid);
        assertTrue(afterRemove.isEmpty(), "被动删除后，对应 PassiveSightObject 应从 registry 移除");

        session.getCapabilityBundle().unregisterUnit(ownerGuid, "test");
    }
}
