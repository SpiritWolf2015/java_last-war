package com.gzc.just.play.last.war.sceneserver.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.protobuf.ByteString;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.compat.ReflectionTestUtils;
import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec;
import com.gzc.just.play.last.war.common.config.cs.SNPCCfg;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/** 配置 payload 解码失败时的容错：单条损坏不应中断整表加载。 */
@DisplayName("配置 payload 解码失败容错")
class ConfigPayloadDecodeFailureTest {

    @Test
    @DisplayName("版本不匹配的条目 SHALL 被跳过，其余条目正常入库")
    void mismatchedVersionEntryIsSkippedWithoutBreakingOthers() {
        ConfigPayloadCodec codec = new ConfigPayloadCodec();
        UnitConfigManager mgr = new UnitConfigManager();
        ReflectionTestUtils.setField(mgr, "codec", codec);

        SNPCCfg first = new SNPCCfg();
        first.eOT = 20001;
        first.collideRadius = 150;

        SNPCCfg second = new SNPCCfg();
        second.eOT = 20002;
        second.collideRadius = 70;

        // 首字节 0x00 表示未知格式版本
        byte[] broken = new byte[]{0x00, 0x01, 0x02};

        CSToSS.NotifyNPCCfgList msg = CSToSS.NotifyNPCCfgList.newBuilder()
            .setMsgid(CSToSS.MsgId.eMsgToSSFromCS_NotifyNPCCfgList)
            .addCfgBytes(ByteString.copyFrom(codec.encode(first)))
            .addCfgBytes(ByteString.copyFrom(broken))
            .addCfgBytes(ByteString.copyFrom(codec.encode(second)))
            .build();

        mgr.loadNpcCfgList(msg);

        TestNpc npc1 = new TestNpc(91001L, 20001);
        mgr.applyTo(npc1);
        assertEquals(1.50, new GameUnitQueryService().getCollisionRadius(npc1), 1e-9, "损坏条目之前的配置应正常入库");

        TestNpc npc2 = new TestNpc(91002L, 20002);
        mgr.applyTo(npc2);
        assertEquals(0.70, new GameUnitQueryService().getCollisionRadius(npc2), 1e-9, "损坏条目之后的配置应正常入库");
    }

    static class TestNpc extends NPC {
        public TestNpc(long objectId, int npcTypeId) {
            super(objectId, npcTypeId, "test-npc", GameObjectCamp.ALL_PEACE, 100, 0, 0, 0, 0);
        }
    }
}
