package com.gzc.just.play.last.war.common.config.cs;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** 配置列表解析的工具契约与调用点上限来源的语义锁测试。 */
class CfgXmlParseIntListTest {

    /** [L1.1] 调用点上限的唯一来源是实际分段数，空文本为 0。 */
    @Test
    void shouldReportRealSegmentCount() {
        assertEquals(3, CfgXml.listSize("1,2,3"));
        assertEquals(1, CfgXml.listSize("7"));
        assertEquals(0, CfgXml.listSize(null));
        assertEquals(0, CfgXml.listSize("   "));
    }

    /** [L1.2] 工具方法保持「返回长度恒为上限、缺失项补 0」契约。 */
    @Test
    void shouldKeepFixedLengthContract() {
        assertArrayEquals(new int[] {1, 2, 0, 0, 0}, CfgXml.parseIntList("1,2", 5));
        assertArrayEquals(new int[] {1, 2}, CfgXml.parseIntList("1,2,3", 2));
        assertArrayEquals(new int[4], CfgXml.parseIntList(null, 4));
        assertArrayEquals(new int[4], CfgXml.parseIntList("   ", 4));
    }
}
