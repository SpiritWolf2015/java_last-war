package com.gzc.just.play.last.war.sceneserver.gameobject.unit;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.protobuf.ByteString;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.compat.ReflectionTestUtils;
import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec;
import com.gzc.just.play.last.war.common.config.cs.SNPCCfg;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;

@DisplayName("NPC 祭坛归属：碰撞组覆盖回归")
class NpcBelongAltarImpactGroupOverrideTest {

    static class TestNpc extends NPC {
        public TestNpc(long objectId, int npcTypeId) {
            super(objectId, npcTypeId, "test-npc", GameObjectCamp.ALL_PEACE, 100, 0, 0, 0, 0);
        }
    }

    @Test
    @DisplayName("Wild NPC 若 belongAltar>0，则碰撞组按 SOLDIER 处理（对齐 C++ GetBelongAltar 特判）")
    void wildNpcBelongAltar_shouldOverrideImpactGroupToSoldier() {
        ConfigPayloadCodec codec = new ConfigPayloadCodec();
        UnitConfigManager mgr = new UnitConfigManager();
        ReflectionTestUtils.setField(mgr, "codec", codec);

        int npcTypeId = 30001;
        SNPCCfg npcCfg = new SNPCCfg();
        npcCfg.eOT = npcTypeId;
        npcCfg.npcCate = 1;          // ENPCCate_WideAnimal
        npcCfg.collideRadius = 70;

        CSToSS.NotifyNPCCfgList npcMsg = CSToSS.NotifyNPCCfgList.newBuilder()
            .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyNPCCfgList)
            .addCfgBytes(ByteString.copyFrom(codec.encode(npcCfg)))
            .build();
        mgr.loadNpcCfgList(npcMsg);

        TestNpc npc = new TestNpc(93001L, npcTypeId);
        mgr.applyTo(npc);

        // cfg 映射：WideAnimal -> WILD
        assertEquals(ImpactGroup.WILD, new BattleUnitImpactService().getImpactGroupId(npc));

        // 祭坛归属覆盖：WILD -> SOLDIER
        npc.setBelongAltar(1);
        assertEquals(ImpactGroup.SOLDIER, new BattleUnitImpactService().getImpactGroupId(npc));
    }
}
