package com.gzc.just.play.last.war.sceneserver.gameobject.unit;

import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.google.protobuf.ByteString;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("NPC 祭坛归属：碰撞组覆盖回归")
class NpcBelongAltarImpactGroupOverrideTest {

    static class TestNpc extends NPC {
        public TestNpc(long objectId, int npcTypeId) {
            super(objectId, npcTypeId, "test-npc", GameObjectCamp.ALL_PEACE, 100, 0, 0, 0, 0);
        }

        @Override
        protected void processAI(long currentTime, long deltaTime) {
            // noop
        }
    }

    @Test
    @DisplayName("Wild NPC 若 belongAltar>0，则碰撞组按 SOLDIER 处理（对齐 C++ GetBelongAltar 特判）")
    void wildNpcBelongAltar_shouldOverrideImpactGroupToSoldier() {
        UnitConfigManager mgr = UnitConfigManager.getInstance();

        int npcTypeId = 30001;
        byte[] npcBytes = new byte[180];
        ByteBuffer nb = ByteBuffer.wrap(npcBytes).order(ByteOrder.LITTLE_ENDIAN);
        nb.putInt(0, npcTypeId);
        nb.putInt(16, 1);    // ENPCCate_WideAnimal
        nb.putInt(148, 70);  // 0.70

        CSToSS.NotifyNPCCfgList npcMsg = CSToSS.NotifyNPCCfgList.newBuilder()
                .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyNPCCfgList)
                .addCfgBytes(ByteString.copyFrom(npcBytes))
                .build();
        mgr.loadNpcCfgList(npcMsg);

        TestNpc npc = new TestNpc(93001L, npcTypeId);
        mgr.applyTo(npc);

        // cfg 映射：WideAnimal -> WILD
        assertEquals(GameUnit.ImpactGroup.WILD, npc.getImpactGroupId());

        // 祭坛归属覆盖：WILD -> SOLDIER
        npc.setBelongAltar(1);
        assertEquals(GameUnit.ImpactGroup.SOLDIER, npc.getImpactGroupId());
    }
}
