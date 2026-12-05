package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.world.TestBundles;
import com.gzc.just.play.last.war.sceneserver.battle.world.TestCapabilitySource;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 单位注册撞号语义：对齐 C++ EnterBattle 的 eEC_GameObjectAlreadyExist
 * （C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle_Scene.cpp:36-41）——
 * AddNPC / AddHero 在注册失败时会释放刚创建的对象并返回 NULL
 * （SSBattle.cpp:1440-1446 / 1508-1514），调用方据此跳过后续动作。
 */
@DisplayName("单位注册撞号：拒绝注册而非覆盖（对齐 C++ eEC_GameObjectAlreadyExist）")
class BattleUnitRegistrationConflictTest {

    @Test
    @DisplayName("撞号时 SHALL 拒绝注册，原有单位保留")
    void duplicateObjGuidShouldBeRejectedAndKeepPreviousUnit() {
        BattleSession session = BattleSessions.create(9901L, "register-conflict");

        NPC first = newNpc(session, 1L, 21006);
        assertTrue(session.getCapabilityBundle().registerUnit(first), "首次注册应成功");

        NPC second = newNpc(session, 1L, 21006);
        assertFalse(session.getCapabilityBundle().registerUnit(second), "撞号时 SHALL 拒绝注册（C++ 直接失败）");
        assertSame(first, session.getCapabilityBundle().getUnit(1L), "原有单位 SHALL 保留，不得被新单位顶掉");
        assertFalse(session.getCapabilityBundle().getAllUnits().contains(second), "被拒绝的单位 SHALL NOT 进入战斗世界");
    }

    @Test
    @DisplayName("同一对象重复注册 SHALL 视为幂等成功")
    void sameUnitRegisteredTwiceShouldBeIdempotent() {
        BattleSession session = BattleSessions.create(9902L, "register-idempotent");

        NPC npc = newNpc(session, 2L, 21006);
        assertTrue(session.getCapabilityBundle().registerUnit(npc));
        assertTrue(session.getCapabilityBundle().registerUnit(npc), "同一对象重复注册 SHALL 幂等成功（C++ 不会出现二次注册）");
        assertSame(npc, session.getCapabilityBundle().getUnit(2L));
    }

    private static NPC newNpc(BattleSession session, long objGuid, int npcTypeId) {
        return new NPC(objGuid, npcTypeId, "npc-" + objGuid, GameObjectCamp.CAMP_1, 1000, 0, 30, 10, 4,
            TestBundles.from(new TestCapabilitySource(session))) {
            // NPC 是抽象类，与 BattleMapNpcManager#createStaticNpc 一致用匿名实现
        };
    }
}
