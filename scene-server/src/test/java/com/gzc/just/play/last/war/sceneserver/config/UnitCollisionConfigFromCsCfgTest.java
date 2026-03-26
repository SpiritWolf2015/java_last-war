package com.gzc.just.play.last.war.sceneserver.config;

import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.google.protobuf.ByteString;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("CS->SS Hero/NPC cfg 下发：碰撞参数可配置")
class UnitCollisionConfigFromCsCfgTest {

    static class TestNpc extends NPC {
        public TestNpc(long objectId, int npcTypeId) {
            super(objectId, npcTypeId, "test-npc", GameObjectCamp.NEUTRAL, 100, 0, 0, 0, 0);
        }

        @Override
        protected void processAI(long currentTime, long deltaTime) {
            // noop
        }
    }

    @Test
    @DisplayName("NotifyHeroCfgList/NotifyNPCCfgList -> UnitConfigManager.applyTo 生效")
    void shouldApplyCollisionParamsFromNotifyCfgLists() {
        UnitConfigManager mgr = UnitConfigManager.getInstance();

        // ---- hero cfg ----
        int heroTypeId = 10001;
        byte[] heroBytes = new byte[220];
        ByteBuffer hb = ByteBuffer.wrap(heroBytes).order(ByteOrder.LITTLE_ENDIAN);
        hb.putInt(0, heroTypeId);
        hb.putInt(196, 50); // 0.50

        CSToSS.NotifyHeroCfgList heroMsg = CSToSS.NotifyHeroCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyHeroCfgList)
                .addCfgBytes(ByteString.copyFrom(heroBytes))
                .build();
        mgr.loadHeroCfgList(heroMsg);

        Hero hero = new Hero(90001L, 1L, heroTypeId, "h", "n", GameObjectCamp.RED, 100, 0);
        mgr.applyTo(hero);
        assertEquals(0.50, hero.getCollisionRadius(), 1e-9);
        assertEquals(GameUnit.ImpactType.GROUP, hero.getImpactType());
        assertEquals(GameUnit.ImpactGroup.HERO, hero.getImpactGroupId());

        // ---- npc cfg ----
        int npcTypeId = 20001;
        byte[] npcBytes = new byte[180];
        ByteBuffer nb = ByteBuffer.wrap(npcBytes).order(ByteOrder.LITTLE_ENDIAN);
        nb.putInt(0, npcTypeId);
        nb.putInt(16, 3);      // ENPCCate_Building
        nb.putInt(140, 80);    // n32ConsumeCP
        nb.putInt(148, 150);   // 1.50
        nb.putInt(156, 70002); // aun32SkillList[1]


        CSToSS.NotifyNPCCfgList npcMsg = CSToSS.NotifyNPCCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyNPCCfgList)
                .addCfgBytes(ByteString.copyFrom(npcBytes))
                .build();
        mgr.loadNpcCfgList(npcMsg);

        TestNpc npc = new TestNpc(91001L, npcTypeId);
        mgr.applyTo(npc);
        assertEquals(1.50, npc.getCollisionRadius(), 1e-9);
        assertEquals(GameUnit.ImpactType.ALL, npc.getImpactType());
        assertEquals(GameUnit.ImpactGroup.ALL, npc.getImpactGroupId());
        assertEquals(70002, mgr.getNpcAbsorbSkillId(npcTypeId));
        assertEquals(80, mgr.getNpcAbsorbCost(npc));

        npc.setBelongAltar(9);
        assertEquals(160, mgr.getNpcAbsorbCost(npc), "祭坛归属怪的吸附成本应翻倍");

    }
}
