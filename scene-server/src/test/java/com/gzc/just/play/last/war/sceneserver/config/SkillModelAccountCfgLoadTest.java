package com.gzc.just.play.last.war.sceneserver.config;

import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.google.protobuf.ByteString;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("SkillModelAccountCfg（二进制表）加载测试")
class SkillModelAccountCfgLoadTest {

    @Test
    @DisplayName("从 NotifySkillModelAccountCfgCfgList 解析出 CacuCate 数组并写入 EffectConfig")
    void loadAccountCfgIntoEffectConfig() {
        // 构造一个最小的 C++ SSkillModelAccountCfg 二进制块（按 Java 侧解析假设的布局写入）
        // 结构大小：1468 bytes
        byte[] bytes = new byte[1468];
        ByteBuffer buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);

        int effectId = 990001;
        // SSkillEffectlBaseCfg
        buf.putInt(0, effectId);
        buf.putInt(4, 1); // eSkillEffectType_Caculate（不影响本测试）
        buf.put(8, (byte) 1); // bIsCoolDown
        buf.putInt(12, 500); // n32TriggerRate: 500/1000


        // asSkillModelList[0].un32SkillEffectID
        buf.putInt(36, 990002);

        // SEffectInfo base = 1188
        int effectInfoBase = 1188;
        buf.putInt(effectInfoBase, 1); // eEffectCate_PhyHurt
        buf.putInt(effectInfoBase + 4, 100); // n32EffectBaseValue
        buf.putInt(effectInfoBase + 8, 0); // n32EffectRate

        // Add: cate[0]=SELF_PHY_ATTACK(1), value[0]=1000
        int addCateBase = effectInfoBase + 12;
        int addValBase = addCateBase + 64;
        buf.putInt(addCateBase, 1);
        buf.putInt(addValBase, 1000);

        // Mult: cate[0]=TAR_LEVEL(31), value[0]=10
        int multCateBase = addValBase + 64;
        int multValBase = multCateBase + 64;
        buf.putInt(multCateBase, 31);
        buf.putInt(multValBase, 10);

        // 暴击配置（对齐 C++ SEffectInfo）：
        // - bIfBlastAttack(BOOLEAN) + padding
        // - n32BlastAttPercent / n32BlastAttRate
        int blastFlagOff = effectInfoBase + 268;
        bytes[blastFlagOff] = 1;
        buf.putInt(blastFlagOff + 4, 300); // 30%（千分比）
        buf.putInt(blastFlagOff + 8, 500); // 额外暴伤（千分比），最终倍率 = (2000 + 500)/1000 = 2.5


        CSToSS.NotifySkillModelAccountCfgCfgList msg = CSToSS.NotifySkillModelAccountCfgCfgList.newBuilder()
                .addCfgBytes(ByteString.copyFrom(bytes))
                .build();

        SkillConfigManager mgr = new com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager();
        mgr.loadSkillModelAccountCfgList(msg);

        EffectConfig ec = mgr.getEffectConfig(effectId);
        assertNotNull(ec);

        assertEquals(effectId, ec.getEffectId());
        assertEquals(100, ec.getBaseValue());
        assertEquals(EffectConfig.EffectType.DAMAGE, ec.getEffectType());
        assertEquals(EffectConfig.DamageType.PHYSICAL, ec.getDamageType());

        assertTrue(ec.hasCaculateModifiers());
        assertEquals(1, ec.getAdditiveCaculateModifiers().size());
        assertEquals(EffectConfig.EffectCaculateCate.SELF_PHY_ATTACK, ec.getAdditiveCaculateModifiers().get(0).getCate());
        assertEquals(1000, ec.getAdditiveCaculateModifiers().get(0).getPermille());

        assertEquals(1, ec.getMultiplicativeCaculateModifiers().size());
        assertEquals(EffectConfig.EffectCaculateCate.TAR_LEVEL, ec.getMultiplicativeCaculateModifiers().get(0).getCate());
        assertEquals(10, ec.getMultiplicativeCaculateModifiers().get(0).getPermille());

        assertEquals(1, ec.getHitNextEffectIds().size());
        assertEquals(990002, ec.getHitNextEffectIds().get(0));

        // 触发概率：500/1000
        assertEquals(0.5f, ec.getTriggerChance(), 0.0001);
        assertTrue(ec.isCooldownEnabled(), "应从二进制 base cfg 中读出 bIsCoolDown=true");

        // 暴击字段：bIfBlastAttack + n32BlastAttPercent/n32BlastAttRate

        assertTrue(ec.isCanCrit());
        assertEquals(300, ec.getBlastRatePermille());
        assertEquals(500, ec.getBlastDamageRatePermille());

    }
}
