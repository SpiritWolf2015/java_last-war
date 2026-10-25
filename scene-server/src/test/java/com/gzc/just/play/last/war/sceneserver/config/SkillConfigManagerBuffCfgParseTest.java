package com.gzc.just.play.last.war.sceneserver.config;

import com.google.protobuf.ByteString;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("SkillConfigManager Buff 配置解析测试")
class SkillConfigManagerBuffCfgParseTest {

    @Test
    @DisplayName("parseSkillModelBufCfg：应解析 bIfClearAtDie 与周边字段")
    void parseSkillModelBufCfgShouldMapClearAtDie() throws Exception {
        int bufCfgBytes = getIntConstant("C_BUF_CFG_BYTES");
        int baseCfgBytes = getIntConstant("C_BASE_CFG_BYTES");
        int nextEffectCfgBytes = getIntConstant("C_NEXT_EFFECT_CFG_BYTES");
        int maxNext = getIntConstant("C_MAX_NEXT");

        ByteBuffer buf = ByteBuffer.allocate(bufCfgBytes).order(ByteOrder.LITTLE_ENDIAN);
        buf.putInt(0, 91001);
        buf.putInt(12, 1000); // triggerRatePermille
        buf.putInt(32, 250);  // releaseDelayMs

        int bbase = baseCfgBytes;
        buf.putInt(bbase + 12, 2);   // eBuffType=negative
        buf.putInt(bbase + 16, 5000);
        buf.putInt(bbase + 20, 1200);
        buf.putInt(bbase + 24, 2);   // ReplaceType.Reset
        buf.putInt(bbase + 28, 3);
        buf.putInt(bbase + 32, 11);
        buf.putInt(bbase + 36, 22);
        buf.put(bbase + 40, (byte) 1); // bIfClearAtDie=true

        int effectInfoBase = bbase + 44 + (nextEffectCfgBytes * maxNext * 3);
        buf.putInt(effectInfoBase, 26);
        buf.putInt(effectInfoBase + 4, 77);

        EffectConfig cfg = invokeParseSkillModelBufCfg(ByteString.copyFrom(buf.array()));
        assertNotNull(cfg);
        assertEquals(91001, cfg.getEffectId());
        assertEquals(EffectConfig.EffectType.DEBUFF, cfg.getEffectType());
        assertEquals(5000, cfg.getDuration());
        assertEquals(1200, cfg.getIntervalTime());
        assertEquals(EffectConfig.ReplaceType.RESET, cfg.getReplaceType());
        assertEquals(3, cfg.getReplaceTimes());
        assertEquals(11, cfg.getRejectId());
        assertEquals(22, cfg.getReplaceId());
        assertTrue(cfg.isClearAtDie(), "应从二进制 Buff 配置中读出 bIfClearAtDie=true");
        assertEquals(26, cfg.getEffectCateCode());
        assertEquals(77.0f, cfg.getBaseValue());
    }

    private static int getIntConstant(String fieldName) throws Exception {
        Field field = SkillConfigManager.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        return field.getInt(null);
    }

    private static EffectConfig invokeParseSkillModelBufCfg(ByteString raw) throws Exception {
        Method method = SkillConfigManager.class.getDeclaredMethod("parseSkillModelBufCfg", ByteString.class);
        method.setAccessible(true);
        return (EffectConfig) method.invoke(new com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager(), raw);
    }
}
