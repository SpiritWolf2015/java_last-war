package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.world.TestBundles;
import com.gzc.just.play.last.war.sceneserver.battle.world.TestCapabilitySource;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 对外下发（GOAppear）的 objguid 取值契约。
 *
 * <p>客户端的建筑实体是按本地配置建的，GUID 恒等于 objIdx（JxBlGame.cs:286-289）；
 * GOAppear 也是按 objguid 查实体决定是否新建（CGLCtrl_GameLogic_MsgHandler.cs:3142）。
 * 因此静态建筑必须原样下发 objIdx；动态单位下发 battle 内序号（首个值 = MiniBattleObjNum + 1），
 * 两者不得相交——否则 1000 图 objIdx 100~111 会被动态单位顶掉（C++ 取 60 时的既有缺陷）。
 */
@DisplayName("对外下发的 objguid 取值：静态建筑=objIdx，动态单位=战斗内序号")
class BattleObjectGuidExportTest {

    private static final long BATTLE_ID = 8801L;

    private static final long MINI_BATTLE_OBJ_NUM = 112L;

    @Test
    @DisplayName("GOAppear：建筑原样下发 objIdx、英雄下发战斗内序号，两者不相交且不重复")
    void goAppearShouldExportStaticObjIdxAndDynamicSequence() {
        BattleSession session = BattleSessions.create(BATTLE_ID, "guid-export");
        Map<Long, List<GSToGC.GOAppear>> appears = new HashMap<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE) {
                try {
                    GSToGC.GOAppear msg = GSToGC.GOAppear.parseFrom(payload);
                    appears.computeIfAbsent(guid, k -> new ArrayList<>()).add(msg);
                } catch (com.google.protobuf.InvalidProtocolBufferException e) {
                    throw new IllegalStateException("parse GOAppear failed", e);
                }
            }
            return true;
        });

        long player1 = 501L;
        long player2 = 502L;

        // 动态单位：战斗内序号，首个值 = 起点 + 1
        long hero1Guid = session.getCapabilityBundle().nextSummonObjGuid();
        long hero2Guid = session.getCapabilityBundle().nextSummonObjGuid();
        assertEquals(MINI_BATTLE_OBJ_NUM + 1, hero1Guid, "首个动态 objguid 应为 MiniBattleObjNum + 1");
        assertEquals(MINI_BATTLE_OBJ_NUM + 2, hero2Guid);

        Hero hero1 = new Hero(hero1Guid, player1, 13001, "HeroA", "P1", GameObjectCamp.CAMP_1, 1000, 200,
            TestBundles.from(new TestCapabilitySource(session)));
        new GameUnitQueryService().getCombatAccess(hero1).initialize(hero1);
        hero1.setVisible(true);
        hero1.setActive(true);
        hero1.setPosX(0);
        hero1.setPosZ(0);

        Hero hero2 = new Hero(hero2Guid, player2, 13002, "HeroB", "P2", GameObjectCamp.CAMP_2, 1000, 200,
            TestBundles.from(new TestCapabilitySource(session)));
        new GameUnitQueryService().getCombatAccess(hero2).initialize(hero2);
        hero2.setVisible(true);
        hero2.setActive(true);
        hero2.setPosX(5);
        hero2.setPosZ(0);

        // 1001 图：objIdx 1 = 基地（21006），objIdx 4 = 炮塔（21004）
        NPC base = new NPC(session.getCapabilityBundle().nextStaticNpcObjGuid(1), 21006, "base", GameObjectCamp.CAMP_1,
            5000, 0, 30, 10, 4,
            TestBundles.from(new TestCapabilitySource(session))) {
            // 匿名实现（NPC 是抽象类，与 BattleMapNpcManager#createStaticNpc 一致）
        };
        new GameUnitQueryService().getCombatAccess(base).initialize(base);
        base.setVisible(true);
        base.setActive(true);
        base.setPosX(3);
        base.setPosZ(0);

        NPC tower = new NPC(session.getCapabilityBundle().nextStaticNpcObjGuid(4), 21004, "tower",
            GameObjectCamp.CAMP_1, 3000, 0, 30, 10, 4,
            TestBundles.from(new TestCapabilitySource(session))) {
        };
        new GameUnitQueryService().getCombatAccess(tower).initialize(tower);
        tower.setVisible(true);
        tower.setActive(true);
        tower.setPosX(8);
        tower.setPosZ(0);

        session.getCapabilityBundle().bindPlayerHeroObjGuid(player1, hero1Guid);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(player2, hero2Guid);
        session.getCapabilityBundle().registerUnit(hero1);
        session.getCapabilityBundle().registerUnit(hero2);
        session.getCapabilityBundle().registerUnit(base);
        session.getCapabilityBundle().registerUnit(tower);

        session.getCapabilityBundle().getSightSystem().tick(1000L,
            session.getPlayerRegistry().getPlayerToHeroObjGuidMap(),
            session.getUnitRegistry().getUnitsMap());

        // GOAppear 是发给「观察者」的：自己不会 appear 给自己，因此汇总所有玩家的视野快照
        Set<Long> exported = new HashSet<>();
        for (List<GSToGC.GOAppear> msgs : appears.values()) {
            assertNotNull(msgs);
            for (GSToGC.GOAppear msg : msgs) {
                Set<Long> inOneMessage = new HashSet<>();
                for (GSToGC.GOAppear.AppearInfo info : msg.getInfoList()) {
                    assertTrue(inOneMessage.add(info.getObjguid()),
                        "同一条 GOAppear 内 objguid 不应重复下发：" + info.getObjguid());
                    exported.add(info.getObjguid());
                }
            }
        }
        assertFalse(exported.isEmpty(), "应至少下发一条 GOAppear");

        // 静态建筑：原样下发配置的 objIdx
        assertTrue(exported.contains(1L), "基地应下发 objIdx=1，实际下发 " + exported);
        assertTrue(exported.contains(4L), "炮塔应下发 objIdx=4，实际下发 " + exported);

        // 动态单位：下发战斗内序号，且不落进静态段
        assertTrue(exported.contains(hero1Guid) || exported.contains(hero2Guid),
            "英雄应下发其战斗内 objguid（" + hero1Guid + "/" + hero2Guid + "），实际下发 " + exported);
        for (Long guid : exported) {
            assertFalse(guid > 20L && guid <= MINI_BATTLE_OBJ_NUM,
                "下发的 objguid 落在静态段与动态起点之间的空隙，需核对分段：" + guid);
        }
    }
}
