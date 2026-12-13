package com.gzc.just.play.last.war.sceneserver.passive;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.PassiveSkillConfigService;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.sight.object.PassiveSightObject;

/**
 * 被动技能 ChildSightObject 视野同步回归测试。
 * <p>
 * 对齐 C++ {@code CSSPassiveSkill} 实现 {@code ISSightObject}、
 * 当 {@code bIfHasStartEffect=true} 时作为 ChildSightObject 挂到施法者身上的语义：
 * <ul>
 *   <li>挂载时发送 {@code NotifyPassitiveSkillLoad(82)}</li>
 *   <li>卸载时发送 {@code NotifyPassitiveSkillUnLoad(83)}</li>
 *   <li>{@code hasStartEffect=false} 时不发送任何通知</li>
 * </ul>
 */
@DisplayName("被动 ChildSight 视野同步")
class PassiveSkillChildSightTest {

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

    @Test
    @DisplayName("hasStartEffect=true：挂载时应发 NotifyPassitiveSkillLoad，卸载时应发 NotifyPassitiveSkillUnLoad")
    void hasStartEffectShouldSendLoadAndUnloadOnAddRemove() throws Exception {
        BattleSession session = BattleSessions.create(1L, "passive-child-sight");

        long ownerPlayerGuid = 201L;
        long ownerGuid = 2001L;

        // 记录收到的协议消息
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

        // 注册 owner hero 并绑定到 playerGuid
        TestGameUnit owner = new TestGameUnit(ownerGuid, GameObjectType.HERO, GameObjectCamp.CAMP_1,
            1000, 200, 10, 10, 10);
        new GameUnitQueryService().getCombatAccess(owner).initialize(owner);
        owner.setVisible(true);
        owner.setActive(true);
        owner.setPosX(10);
        owner.setPosZ(0);

        // owner 绑定 playerGuid：aoiSendToVisibleWatchers 兜底逻辑会确保 owner 的 player 能收到
        session.getCapabilityBundle().bindPlayerHeroObjGuid(ownerPlayerGuid, ownerGuid);
        session.getCapabilityBundle().registerUnit(owner);

        // 创建 hasStartEffect=true 的被动配置并注册到 ConfigManager
        PassiveSkillConfig cfg = new PassiveSkillConfig();
        cfg.setPassiveSkillId(5001);
        cfg.setHasStartEffect(true);
        new PassiveSkillConfigService().addTriggerType(cfg, PassiveSkillTriggerType.ATTACKED);
        session.getCapabilityBundle().getPassiveSkillConfig().register(cfg);

        // 挂载被动
        PassiveSkillManager pm = session.getPassiveSkillManager();
        long uid = pm.addPassiveSkill(owner, 5001);
        assertTrue(uid > 0, "addPassiveSkill 应返回有效 uniqueId");

        boolean registeredPassiveSightObject =
            session.getCapabilityBundle().getSightSystem().getSightObjectRegistry().snapshotObjectGuids().stream()
                .map(guid -> session.getCapabilityBundle().getSightSystem().getSightObjectRegistry()
                    .getObject(guid != null ? guid : 0L))
                .filter(PassiveSightObject.class::isInstance)
                .map(PassiveSightObject.class::cast)
                .anyMatch(obj -> obj.getPassiveUniqueId() == uid && obj.getPassiveSkillId() == 5001
                    && obj.getParentObjGuid() == ownerGuid);

        assertTrue(registeredPassiveSightObject, "hasStartEffect=true 的被动应注册为显式 PassiveSightObject");

        // 验证：应收到 NotifyPassitiveSkillLoad（key 为 owner 的 playerGuid）
        List<GSToGC.NotifyPassitiveSkillLoad> loadMsgs = loads.get(ownerPlayerGuid);

        assertNotNull(loadMsgs, "hasStartEffect=true 时应发送 NotifyPassitiveSkillLoad");
        assertEquals(1, loadMsgs.size());
        GSToGC.NotifyPassitiveSkillLoad loadMsg = loadMsgs.get(0);
        assertEquals(ownerGuid, loadMsg.getGuid());
        assertEquals(5001, loadMsg.getSkillid());
        assertEquals((int) uid, loadMsg.getUniqueid());

        // 卸载被动
        pm.removePassiveSkill(uid);
        pm.tick(1100, 100);

        boolean stillRegistered = session.getCapabilityBundle().getSightSystem().getSightObjectRegistry()
            .snapshotObjectGuids().stream()
            .map(guid -> session.getCapabilityBundle().getSightSystem().getSightObjectRegistry()
                .getObject(guid != null ? guid : 0L))
            .filter(PassiveSightObject.class::isInstance)
            .map(PassiveSightObject.class::cast)
            .anyMatch(obj -> obj.getPassiveUniqueId() == uid);

        assertFalse(stillRegistered, "被动卸载后对应的 PassiveSightObject 也应从 registry 清理");

        // 验证：应收到 NotifyPassitiveSkillUnLoad（key 为 owner 的 playerGuid）
        List<GSToGC.NotifyPassitiveSkillUnLoad> unloadMsgs = unloads.get(ownerPlayerGuid);

        assertNotNull(unloadMsgs, "hasStartEffect=true 时应发送 NotifyPassitiveSkillUnLoad");
        assertEquals(1, unloadMsgs.size());
        GSToGC.NotifyPassitiveSkillUnLoad unloadMsg = unloadMsgs.get(0);
        assertEquals(ownerGuid, unloadMsg.getGuid());
        assertEquals(5001, unloadMsg.getSkillid());
        assertEquals((int) uid, unloadMsg.getUniqueid());

        session.getCapabilityBundle().unregisterUnit(ownerGuid, "test");
    }

    @Test
    @DisplayName("hasStartEffect=false：挂载/卸载时不应发送 Load/UnLoad 通知")
    void hasStartEffectFalseShouldNotSendNotifications() throws Exception {
        BattleSession session = BattleSessions.create(2L, "passive-child-sight-noeffect");

        long ownerPlayerGuid = 202L;
        long ownerGuid = 2002L;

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

        TestGameUnit owner = new TestGameUnit(ownerGuid, GameObjectType.HERO, GameObjectCamp.CAMP_1,
            1000, 200, 10, 10, 10);
        new GameUnitQueryService().getCombatAccess(owner).initialize(owner);
        owner.setVisible(true);
        owner.setActive(true);
        owner.setPosX(10);
        owner.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(ownerPlayerGuid, ownerGuid);
        session.getCapabilityBundle().registerUnit(owner);

        // 创建 hasStartEffect=false 的被动配置并注册到 ConfigManager
        PassiveSkillConfig cfg = new PassiveSkillConfig();
        cfg.setPassiveSkillId(5002);
        cfg.setHasStartEffect(false);
        new PassiveSkillConfigService().addTriggerType(cfg, PassiveSkillTriggerType.ATTACKED);
        session.getCapabilityBundle().getPassiveSkillConfig().register(cfg);

        PassiveSkillManager pm = session.getPassiveSkillManager();
        long uid = pm.addPassiveSkill(owner, 5002);
        pm.removePassiveSkill(uid);
        pm.tick(1100, 100);

        // 验证：不应收到任何 Load/UnLoad 通知
        assertNull(loads.get(ownerPlayerGuid), "hasStartEffect=false 时不应发送 NotifyPassitiveSkillLoad");
        assertNull(unloads.get(ownerPlayerGuid), "hasStartEffect=false 时不应发送 NotifyPassitiveSkillUnLoad");

        session.getCapabilityBundle().unregisterUnit(ownerGuid, "test");
    }
}
