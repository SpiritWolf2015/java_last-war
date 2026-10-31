package com.gzc.just.play.last.war.centralserver.config.cs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.config.cs.SEffectInfo;
import com.gzc.just.play.last.war.common.config.cs.SNextSkillEffectCfg;

/**
 * 技能事件串解析回归测试（移植 C++ SpilitEventStr / DoEventStr）。
 */
@DisplayName("SkillEventParser：事件串解析")
class SkillEventParserTest {

    private static SNextSkillEffectCfg[] newSlots() {
        SNextSkillEffectCfg[] slots = new SNextSkillEffectCfg[16];
        for (int i = 0; i < slots.length; i++) {
            slots[i] = new SNextSkillEffectCfg();
        }
        return slots;
    }

    @Test
    @DisplayName("单项带延迟 SHALL 解析出效果 id 与延迟")
    void parsesSingleWithDelay() {
        SNextSkillEffectCfg[] slots = newSlots();

        SkillEventParser.parse("20025:1000", slots);

        assertEquals(20025, slots[0].skillEffectID);
        assertEquals(1000, slots[0].delay);
    }

    @Test
    @DisplayName("多项 SHALL 按分号顺序写入")
    void parsesMultipleItems() {
        SNextSkillEffectCfg[] slots = newSlots();

        SkillEventParser.parse("20025:1000;20030:500", slots);

        assertEquals(20025, slots[0].skillEffectID);
        assertEquals(1000, slots[0].delay);
        assertEquals(20030, slots[1].skillEffectID);
        assertEquals(500, slots[1].delay);
    }

    @Test
    @DisplayName("括号内子项 SHALL 并列写入并登记到父项的依赖表")
    void parsesNestedDependencies() {
        SNextSkillEffectCfg[] slots = newSlots();

        SkillEventParser.parse("20025:1000(20026:0,20017:500);20030:1000", slots);

        assertEquals(20025, slots[0].skillEffectID, "父项占第 0 槽");
        assertEquals(20026, slots[1].skillEffectID, "第一个子项占第 1 槽");
        assertEquals(20017, slots[2].skillEffectID, "第二个子项占第 2 槽");
        assertEquals(500, slots[2].delay);
        assertEquals(20030, slots[3].skillEffectID, "括号内结束后继续写后续项");

        assertEquals(20026, slots[0].dependedArr[0], "子项 1 登记进父项依赖表");
        assertEquals(20017, slots[0].dependedArr[1], "子项 2 登记进父项依赖表");
        assertEquals(0, slots[0].dependedArr[2], "未使用的依赖位保持 0");
    }

    @Test
    @DisplayName("加算/乘算列表 SHALL 按分号解析成两组数组")
    void parsesRateList() {
        SEffectInfo effect = new SEffectInfo();

        SkillEventParser.parseRateList("1:500;2:300", effect.addCacuCate, effect.addCacuValue);

        assertEquals(1, effect.addCacuCate[0]);
        assertEquals(500, effect.addCacuValue[0]);
        assertEquals(2, effect.addCacuCate[1]);
        assertEquals(300, effect.addCacuValue[1]);
        assertEquals(0, effect.multCacuCate[0], "未解析的乘算组保持 0");
        assertNotEquals(0, effect.addCacuCate[0]);
    }
}
