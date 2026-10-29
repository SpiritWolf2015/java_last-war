package com.gzc.just.play.last.war.common.config.cs;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** ConfigPayloadCodec 往返与新格式约束验证。 */
class ConfigPayloadCodecTest {

    private final ConfigPayloadCodec codec = new ConfigPayloadCodec();

    /** cs 包下全部共享配置 POJO，新增 POJO 时应同步登记 */
    private static final List<Class<?>> POJO_TYPES = Arrays.asList(
            SEffectInfo.class, SFightProperty.class, SGoodsCfg.class, SHeroBuyCfg.class,
            SHeroCfg.class, SHeroChooseCfg.class, SNPCCfg.class, SNextSkillEffectCfg.class,
            SPassiveEffectCfg.class, SPassiveSkillCfg.class, SRobotAICfg.class,
            SRobotAIPathCfg.class, SSNewSkillCfg.class, SShopCfg.class,
            SSkillModelAccountCfg.class, SSkillModelBaseCfg.class, SSkillModelBufCfg.class,
            SSkillModelEmitCfg.class, SSkillModelLeadingCfg.class, SSkillModelLinkCfg.class,
            SSkillModelMoveCfg.class, SSkillModelPurificationCfg.class, SSkillModelRangeCfg.class,
            SSkillModelSwitchCfg.class, SSkillModuleSummonCfg.class);

    @Test
    void everyPojoSurvivesRoundTripWithDefaultValues() throws Exception {
        for (Class<?> type : POJO_TYPES) {
            Object origin = type.getDeclaredConstructor().newInstance();
            byte[] payload = codec.encode(origin);
            Object decoded = codec.decode(payload, type);
            assertNotNull(decoded, "decoded null for " + type.getSimpleName());
            assertSameFields(origin, decoded);
        }
    }

    @Test
    void heroCfgRoundTripKeepsFilledValues() {
        SHeroCfg origin = new SHeroCfg();
        origin.eOT = 10001;
        origin.n64Cost = 0L;
        origin.magicCate = 2;
        origin.attackWay = 1;
        origin.baseExp = 1200;
        origin.expGrowth = 130;
        origin.cpRecover = 3000;
        origin.collideRadius = 1500;
        origin.skillList[0] = 30001;
        origin.skillList[1] = 30002;
        origin.passitiveSkillList[0] = 50001;
        origin.emitPos[0] = 1.5f;
        origin.emitPos[2] = -2.25f;
        origin.onHitPos[1] = 0.75f;
        origin.buyItemList[0] = 40001;
        origin.baseFP.attackDist = 3200;
        origin.growthFP.maxHP = 8800;

        SHeroCfg decoded = codec.decode(codec.encode(origin), SHeroCfg.class);

        assertEquals(origin.eOT, decoded.eOT);
        assertEquals(origin.n64Cost, decoded.n64Cost);
        assertEquals(origin.magicCate, decoded.magicCate);
        assertEquals(origin.attackWay, decoded.attackWay);
        assertEquals(origin.baseExp, decoded.baseExp);
        assertEquals(origin.expGrowth, decoded.expGrowth);
        assertEquals(origin.cpRecover, decoded.cpRecover);
        assertEquals(origin.collideRadius, decoded.collideRadius);
        assertArrayEquals(origin.skillList, decoded.skillList);
        assertArrayEquals(origin.passitiveSkillList, decoded.passitiveSkillList);
        assertArrayEquals(origin.emitPos, decoded.emitPos);
        assertArrayEquals(origin.onHitPos, decoded.onHitPos);
        assertArrayEquals(origin.buyItemList, decoded.buyItemList);
        assertEquals(origin.baseFP.attackDist, decoded.baseFP.attackDist);
        assertEquals(origin.growthFP.maxHP, decoded.growthFP.maxHP);
    }

    @Test
    void payloadStartsWithFormatVersion() {
        byte[] payload = codec.encode(new SNPCCfg());
        assertEquals(ConfigPayloadCodec.FORMAT_VERSION_MSGPACK_MAP, payload[0]);
        assertTrue(payload.length > 1);
    }

    @Test
    void floatIsEncodedAsFloat32() {
        SHeroCfg origin = new SHeroCfg();
        origin.emitPos[0] = 1.5f;
        byte[] payload = codec.encode(origin);
        for (byte b : payload) {
            assertFalse((b & 0xFF) == 0xCB, "payload must not contain msgpack float64 marker");
        }
        assertEquals(1.5f, codec.decode(payload, SHeroCfg.class).emitPos[0]);
    }

    @Test
    void unknownFieldIsIgnoredByDecoder() {
        Map<String, Object> withExtra = new LinkedHashMap<>();
        withExtra.put("eOT", 10001);
        withExtra.put("collideRadius", 1500);
        withExtra.put("fieldAddedInFutureVersion", 12345);

        SHeroCfg decoded = codec.decode(codec.encode(withExtra), SHeroCfg.class);
        assertEquals(10001, decoded.eOT);
        assertEquals(1500, decoded.collideRadius);
    }

    @Test
    void mismatchedFormatVersionIsRejected() {
        byte[] payload = codec.encode(new SNPCCfg());
        payload[0] = 0x00;
        assertThrows(ConfigPayloadFormatException.class, () -> codec.decode(payload, SNPCCfg.class));
    }

    @Test
    void emptyPayloadIsRejected() {
        assertThrows(ConfigPayloadFormatException.class, () -> codec.decode(new byte[0], SNPCCfg.class));
        assertThrows(ConfigPayloadFormatException.class, () -> codec.decode(null, SNPCCfg.class));
    }

    /** 逐元素比对数组：基本类型元素直接比值，POJO 元素递归比字段（POJO 未重写 equals） */
    private static void assertSameArray(Object expected, Object actual, String where)
            throws IllegalAccessException {
        int len = Array.getLength(expected);
        assertEquals(len, Array.getLength(actual), where + " length");
        for (int i = 0; i < len; i++) {
            Object ea = Array.get(expected, i);
            Object eb = Array.get(actual, i);
            String whereI = where + "[" + i + "]";
            if (ea == null || eb == null) {
                assertEquals(ea, eb, whereI);
            } else if (ea.getClass().getName().startsWith("java")) {
                assertEquals(ea, eb, whereI);
            } else {
                assertSameFields(ea, eb);
            }
        }
    }

    /** 递归比对两个同类型对象的全部 public 字段（含数组与嵌套 POJO） */
    private static void assertSameFields(Object expected, Object actual) throws IllegalAccessException {
        assertEquals(expected.getClass(), actual.getClass());
        for (Field field : expected.getClass().getFields()) {
            Object a = field.get(expected);
            Object b = field.get(actual);
            String where = expected.getClass().getSimpleName() + "." + field.getName();
            if (a == null || b == null) {
                assertEquals(a, b, where);
            } else if (a.getClass().isArray()) {
                assertSameArray(a, b, where);
            } else if (a instanceof List<?>) {
                assertEquals(a, b, where);
            } else if (a.getClass().getName().startsWith("java")) {
                assertEquals(a, b, where);
            } else {
                assertSameFields(a, b);
            }
        }
    }
}
