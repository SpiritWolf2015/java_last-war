package com.gzc.just.play.last.war.sceneserver.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.config.cs.SSkillModelBufCfg;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitImpactService;
import com.gzc.just.play.last.war.sceneserver.battle.system.CampRelationService;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillTypeService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;

@DisplayName("SkillConfigManager Buff 配置解析测试")
class SkillConfigManagerBuffCfgParseTest {

    /** 反射调用解析方法的实例承载者。 */
    private static final SkillConfigManager MANAGER = new SkillConfigManager(new CampRelationService(
        new ProcessGameObjectCampQueryDao()), new BattleUnitImpactService(), new SkillTypeService());

    @Test
    @DisplayName("toBufEffectConfig：应映射 bEffect0ClearWhenDie 与周边字段")
    void toBufEffectConfigShouldMapClearAtDie() throws Exception {
        SSkillModelBufCfg src = new SSkillModelBufCfg();
        // SSkillEffectlBaseCfg
        src.skillModelID = 91001;
        src.triggerRate = 1000;
        src.releaseTimeDelay = 250;

        // Buff 派生字段
        src.buffType = 2;             // eBuffType=negative
        src.effectLastTick = 5000;
        src.effectInterval = 1200;
        src.replaceType = 2;          // ReplaceType.Reset
        src.replaceTimes = 3;
        src.rejectId = 11;
        src.replaceId = 22;
        src.ifClearAtDie = true;

        // SEffectInfo
        src.effectInfo.effectCate = 26;
        src.effectInfo.effectBaseValue = 77;

        EffectConfig cfg = invokeToBufEffectConfig(src);
        assertNotNull(cfg);
        assertEquals(91001, cfg.getEffectId());
        assertEquals(EffectType.DEBUFF, cfg.getEffectType());
        assertEquals(5000, cfg.getDuration());
        assertEquals(1200, cfg.getIntervalTime());
        assertEquals(ReplaceType.RESET, cfg.getReplaceType());
        assertEquals(3, cfg.getReplaceTimes());
        assertEquals(11, cfg.getRejectId());
        assertEquals(22, cfg.getReplaceId());
        assertTrue(cfg.isClearAtDie(), "应从 Buff 配置中读出 bEffect0ClearWhenDie=true");
        assertEquals(26, cfg.getEffectCateCode());
        assertEquals(77.0f, cfg.getBaseValue());
    }

    private static EffectConfig invokeToBufEffectConfig(SSkillModelBufCfg src) throws Exception {
        Method method = SkillConfigManager.class.getDeclaredMethod("toBufEffectConfig", SSkillModelBufCfg.class);
        method.setAccessible(true);
        return (EffectConfig) method.invoke(MANAGER, src);
    }
}
