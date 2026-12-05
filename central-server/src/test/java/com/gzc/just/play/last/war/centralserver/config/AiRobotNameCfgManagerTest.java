package com.gzc.just.play.last.war.centralserver.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** AI 名字表与头像表加载回归（对齐 C++ CCSCfgMgr::LoadAiRobotName / LoadHeadSelect）。 */
@DisplayName("AI 名字与头像配置加载")
class AiRobotNameCfgManagerTest {

    @Test
    @DisplayName("名字表 2301 项唯一且中文解码正常，头像表 34 条")
    void loadsCppConfigTables() {
        AiRobotNameCfgManager manager = new AiRobotNameCfgManager();
        manager.init();
        assertEquals(2301, manager.getAiRobotNames().size());
        assertEquals(2301, manager.getAiRobotNameCheck().size(),
            "中文转码失败会让所有名字塌缩成同一串，去重数 SHALL 等于总数");
        assertEquals(34, manager.getHeroHeadIds().size());
        assertTrue(manager.getAiRobotNameCheck().contains("银狼守护者"));
        assertTrue(manager.containsAiRobotName("银狼暴君"));
        assertFalse(manager.containsAiRobotName("不存在的昵称"));
        assertTrue(manager.getHeroHeadIds().contains(16), "首条 info 的 Atlas_Num=16");
    }
}
