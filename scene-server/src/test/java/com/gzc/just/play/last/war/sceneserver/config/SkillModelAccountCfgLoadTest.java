package com.gzc.just.play.last.war.sceneserver.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.protobuf.ByteString;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelAccountCfg;
import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;

@DisplayName("SkillModelAccountCfg（msgpack 表）加载测试")
class SkillModelAccountCfgLoadTest {

    @Test
    @DisplayName("从 NotifySkillModelAccountCfgCfgList 解析出 CacuCate 数组并写入 EffectConfig")
    void loadAccountCfgIntoEffectConfig() {
        int effectId = 990001;

        SSkillModelAccountCfg src = new SSkillModelAccountCfg();
        // SSkillEffectlBaseCfg
        src.skillModelID = effectId;
        src.skillModelType = 1;             // eSkillEffectType_Caculate（不影响本测试）
        src.isCoolDown = true;
        src.triggerRate = 500;              // n32TriggerRate: 500/1000
        src.skillModelList[0].skillEffectID = 990002;

        // SEffectInfo
        src.effectInfo.effectCate = 1;      // eEffectCate_PhyHurt
        src.effectInfo.effectBaseValue = 100;
        src.effectInfo.effectRate = 0;

        // 加算：cate[0]=SELF_PHY_ATTACK(1)，value[0]=1000
        src.effectInfo.addCacuCate[0] = 1;
        src.effectInfo.addCacuValue[0] = 1000;

        // 乘算：cate[0]=TAR_LEVEL(31)，value[0]=10
        src.effectInfo.multCacuCate[0] = 31;
        src.effectInfo.multCacuValue[0] = 10;

        // 暴击配置（对齐 C++ SEffectInfo）：bIfBlastAttack + n32BlastAttPercent/n32BlastAttRate
        src.effectInfo.ifBlastAttack = true;
        src.effectInfo.blastAttPercent = 300; // 30%（千分比）
        src.effectInfo.blastAttRate = 500;    // 额外暴伤（千分比），最终倍率 = (2000 + 500)/1000 = 2.5

        ConfigPayloadCodec codec = new ConfigPayloadCodec();
        CSToSS.NotifySkillModelAccountCfgCfgList msg = CSToSS.NotifySkillModelAccountCfgCfgList.newBuilder()
            .addCfgBytes(ByteString.copyFrom(codec.encode(src)))
            .build();

        SkillConfigManager mgr = new com.gzc.just.play.last.war.sceneserver.config.SkillConfigManager();
        ReflectionTestUtils.setField(mgr, "codec", codec);
        mgr.loadSkillModelAccountCfgList(msg);

        EffectConfig ec = mgr.getEffectConfig(effectId);
        assertNotNull(ec);

        assertEquals(effectId, ec.getEffectId());
        assertEquals(100, ec.getBaseValue());
        assertEquals(EffectConfig.EffectType.DAMAGE, ec.getEffectType());
        assertEquals(EffectConfig.DamageType.PHYSICAL, ec.getDamageType());

        assertTrue(ec.hasCaculateModifiers());
        assertEquals(1, ec.getAdditiveCaculateModifiers().size());
        assertEquals(EffectConfig.EffectCaculateCate.SELF_PHY_ATTACK,
            ec.getAdditiveCaculateModifiers().get(0).getCate());
        assertEquals(1000, ec.getAdditiveCaculateModifiers().get(0).getPermille());

        assertEquals(1, ec.getMultiplicativeCaculateModifiers().size());
        assertEquals(EffectConfig.EffectCaculateCate.TAR_LEVEL,
            ec.getMultiplicativeCaculateModifiers().get(0).getCate());
        assertEquals(10, ec.getMultiplicativeCaculateModifiers().get(0).getPermille());

        assertEquals(1, ec.getHitNextEffectIds().size());
        assertEquals(990002, ec.getHitNextEffectIds().get(0));

        // 触发概率：500/1000
        assertEquals(0.5f, ec.getTriggerChance(), 0.0001);
        assertTrue(ec.isCooldownEnabled(), "应从 base cfg 中读出 bIsCoolDown=true");

        // 暴击字段：bIfBlastAttack + n32BlastAttPercent/n32BlastAttRate

        assertTrue(ec.isCanCrit());
        assertEquals(300, ec.getBlastRatePermille());
        assertEquals(500, ec.getBlastDamageRatePermille());

    }
}
