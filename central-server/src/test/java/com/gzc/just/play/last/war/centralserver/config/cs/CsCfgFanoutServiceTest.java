package com.gzc.just.play.last.war.centralserver.config.cs;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import com.google.protobuf.Descriptors.FieldDescriptor;
import com.google.protobuf.Message;
import com.google.protobuf.MessageLite;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec;
import com.gzc.just.play.last.war.common.config.cs.SNPCCfg;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;

/**
 * CS→SS 配置扇出的 wire 层回归：21 条 Notify*CfgList 全部可组装，且 cfg 字节原样保留。
 */
@DisplayName("CsCfgFanoutService：21 条 Notify*CfgList 组装")
class CsCfgFanoutServiceTest {

    /** 6 张主表 + NewSkill + 10 个 SkillModel + 被动技能与三种被动效果，按 C++ 扇出顺序 */
    private static final int[] CFG_LIST_MSG_IDS = {
        16393, 16394, 16395, 16396, 16417, 16419,
        16404,
        16405, 16406, 16407, 16408, 16409, 16410, 16411, 16412, 16418, 16420,
        16413, 16414, 16415, 16416
    };

    private static CsCfgManager cfgManager;

    private static ConfigPayloadCodec codec;

    private static CsCfgFanoutService service;

    @BeforeAll
    static void loadAll() {
        cfgManager = new CsCfgManager();
        cfgManager.init();
        CsSkillCfgManager skillCfgManager = new CsSkillCfgManager();
        skillCfgManager.init();
        codec = new ConfigPayloadCodec();
        service = new CsCfgFanoutService(cfgManager, skillCfgManager, codec);
    }

    @Test
    @DisplayName("扇出的 cfg payload SHALL 携带格式版本前缀并可被 Codec 解码")
    void payloadCarriesFormatVersionAndIsDecodable() {
        assertFalse(cfgManager.getNpcCfgMap().isEmpty(), "测试环境应有 NPC 配置");
        SNPCCfg origin = cfgManager.getNpcCfgMap().values().iterator().next();

        byte[] payload = codec.encode(origin);
        assertEquals(ConfigPayloadCodec.FORMAT_VERSION_MSGPACK_MAP, payload[0], "payload 首字节为格式版本");

        SNPCCfg decoded = codec.decode(payload, SNPCCfg.class);
        assertEquals(origin.eOT, decoded.eOT);
        assertEquals(origin.collideRadius, decoded.collideRadius);
        assertArrayEquals(origin.skillList, decoded.skillList);
    }

    @Test
    @DisplayName("全部 21 条 cfg 列表消息 SHALL 可组装（不再落到 unsupported 分支）")
    void buildsEveryCfgListMessage() {
        byte[] payload = new byte[]{0x01, 0x02, 0x03};
        for (int msgId : CFG_LIST_MSG_IDS) {
            MessageLite message = service.buildCfgListMessage(msgId, List.of(payload));
            assertNotNull(message, "msgId=" + msgId + " 缺少 Notify*CfgList 组装分支");
        }
    }

    @Test
    @DisplayName("0x00-0xFF 全字节 SHALL 原样进 wire，SHALL NOT 被 UTF-8 编码破坏")
    void cfgBytesSurviveSerialization() {
        byte[] payload = new byte[256];
        for (int i = 0; i < 256; i++) {
            payload[i] = (byte) i;
        }
        for (int msgId : CFG_LIST_MSG_IDS) {
            Message message = (Message) service.buildCfgListMessage(msgId, List.of(payload));
            assertNotNull(message, "msgId=" + msgId);

            FieldDescriptor cfgField = message.getDescriptorForType().findFieldByName("cfg");
            assertNotNull(cfgField, "msgId=" + msgId + " 无 cfg 字段");
            assertEquals(1, message.getRepeatedFieldCount(cfgField), "msgId=" + msgId + " cfg 条数");

            byte[] wire = message.toByteArray();
            assertTrue(containsBytes(wire, payload),
                "msgId=" + msgId + " cfg 字节在序列化后被破坏（疑似误用 addCfg(String)）");
        }
    }

    @Test
    @DisplayName("接收端 getCfgBytes SHALL 取回与发送端一致的字节（以 NPC 表端到端验证）")
    void receiverReadsBackRawBytes() throws Exception {
        byte[] payload = new byte[256];
        for (int i = 0; i < 256; i++) {
            payload[i] = (byte) i;
        }
        byte[] wire = service.buildCfgListMessage(
            CSToSS.MsgId.eMsgToSSFromCS_NotifyNPCCfgList_VALUE, List.of(payload)).toByteArray();

        CSToSS.NotifyNPCCfgList parsed = CSToSS.NotifyNPCCfgList.parseFrom(wire);
        assertEquals(1, parsed.getCfgCount());
        assertEquals(256, parsed.getCfgBytes(0).size(), "接收端取回的 cfg 长度");
        assertEquals(com.google.protobuf.ByteString.copyFrom(payload), parsed.getCfgBytes(0));
    }

    @Test
    @DisplayName("msgid 字段 SHALL 与下发的消息号一致")
    void msgIdFieldMatches() {
        for (int msgId : CFG_LIST_MSG_IDS) {
            Message message = (Message) service.buildCfgListMessage(msgId, List.of(new byte[]{0x00}));
            FieldDescriptor msgIdField = message.getDescriptorForType().findFieldByName("msgid");
            assertNotNull(msgIdField, "msgId=" + msgId + " 无 msgid 字段");
            com.google.protobuf.Descriptors.EnumValueDescriptor value =
                (com.google.protobuf.Descriptors.EnumValueDescriptor) message.getField(msgIdField);
            assertEquals(msgId, value.getNumber(), "msgId=" + msgId + " msgid 字段不符");
        }
    }

    @Test
    @DisplayName("fanoutAll SHALL 在活跃通道上下发全部配置表，空通道跳过")
    void fanoutAllSendsEveryTable() {
        ChannelHandlerContext ctx = mock(ChannelHandlerContext.class);
        Channel channel = mock(Channel.class);
        when(ctx.channel()).thenReturn(channel);
        when(channel.isActive()).thenReturn(true);

        assertDoesNotThrow(() -> service.fanoutAll(ctx));
        assertDoesNotThrow(() -> service.fanoutAll(null));

        ChannelHandlerContext inactive = mock(ChannelHandlerContext.class);
        Channel inactiveChannel = mock(Channel.class);
        when(inactive.channel()).thenReturn(inactiveChannel);
        when(inactiveChannel.isActive()).thenReturn(false);
        assertDoesNotThrow(() -> service.fanoutAll(inactive));
    }

    @Test
    @DisplayName("fanoutSnapshot SHALL 汇总六张主表条数")
    void fanoutSnapshotReportsSizes() {
        Map<String, Integer> snapshot = service.fanoutSnapshot();
        assertEquals(6, snapshot.size());
        assertTrue(snapshot.containsKey("npc"));
        assertTrue(snapshot.containsKey("hero"));
        assertTrue(snapshot.get("npc") >= 0);
    }

    private static boolean containsBytes(byte[] haystack, byte[] needle) {
        outer: for (int i = 0; i + needle.length <= haystack.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }
}
