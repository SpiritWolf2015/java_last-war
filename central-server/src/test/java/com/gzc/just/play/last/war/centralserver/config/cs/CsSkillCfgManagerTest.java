package com.gzc.just.play.last.war.centralserver.config.cs;

import com.gzc.just.play.last.war.common.config.cs.SSNewSkillCfg;
import com.gzc.just.play.last.war.common.config.cs.SSkillModelAccountCfg;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 移植 C++ CSCfgMgr 技能类配置加载的回归测试（15 张表）。
 */
@DisplayName("CsSkillCfgManager：NewSkill / SkillModel / 被动 加载")
class CsSkillCfgManagerTest {

    private static CsSkillCfgManager manager;

    @BeforeAll
    static void loadAll() {
        manager = new CsSkillCfgManager();
        manager.init();
    }

    @Test
    @DisplayName("SkillCfg_manager SHALL 加载技能本体配置")
    void loadsNewSkillCfg() {
        Map<Integer, SSNewSkillCfg> skills = manager.getNewSkillCfgMap();

        assertFalse(skills.isEmpty(), "SkillCfg_manager 不应为空");
        SSNewSkillCfg any = skills.values().iterator().next();
        assertNotNull(any);
        assertFalse(any.skillID == 0, "技能 id 应大于 0");
    }

    @Test
    @DisplayName("十类技能模型表 SHALL 全部加载")
    void loadsAllSkillModelTables() {
        assertFalse(manager.getAccountCfgMap().isEmpty(), "account");
        assertFalse(manager.getLeadingCfgMap().isEmpty(), "leading");
        assertFalse(manager.getEmitCfgMap().isEmpty(), "emit");
        assertFalse(manager.getRangeCfgMap().isEmpty(), "range/area");
        assertFalse(manager.getBufCfgMap().isEmpty(), "buff");
        assertFalse(manager.getSummonCfgMap().isEmpty(), "summon");
        assertFalse(manager.getMoveCfgMap().isEmpty(), "move");
        assertFalse(manager.getSwitchCfgMap().isEmpty(), "switch");
        assertFalse(manager.getPurificationCfgMap().isEmpty(), "purification");
        assertFalse(manager.getLinkCfgMap().isEmpty(), "link");
    }

    @Test
    @DisplayName("技能模型 SHALL 带正确的模型类型与模型 id")
    void skillModelCarriesTypeAndId() {
        SSkillModelAccountCfg account = manager.getAccountCfgMap().values().iterator().next();

        assertEquals(CsSkillCfgManager.TYPE_CACULATE, account.skillModelType);
        assertFalse(account.skillModelID == 0, "模型 id 应大于 0");
    }

    @Test
    @DisplayName("被动技能与三种被动效果 SHALL 全部加载")
    void loadsPassiveTables() {
        assertFalse(manager.getPassiveSkillCfgMap().isEmpty(), "passitive");
        assertFalse(manager.getBloodSeekCfgMap().isEmpty(), "bloodseek");
        assertFalse(manager.getReboundCfgMap().isEmpty(), "rebound");
        assertFalse(manager.getReliveCfgMap().isEmpty(), "relive");
    }
}
