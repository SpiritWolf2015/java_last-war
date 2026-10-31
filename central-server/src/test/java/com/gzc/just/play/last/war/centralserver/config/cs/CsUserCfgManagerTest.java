package com.gzc.just.play.last.war.centralserver.config.cs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.config.cs.SHeroBuyCfg;
import com.gzc.just.play.last.war.common.config.cs.SHeroChooseCfg;

/**
 * 移植 C++ CSUserCfgMgr 中与英雄相关的配置加载回归测试。
 */
@DisplayName("CsUserCfgManager：HeroBuyCfg / HeroChooseCfg 加载")
class CsUserCfgManagerTest {

    private static CsUserCfgManager manager;

    @BeforeAll
    static void loadAll() {
        manager = new CsUserCfgManager();
        manager.init();
    }

    @Test
    @DisplayName("HeroBuyCfg SHALL 加载 63 条商品配置")
    void loadsHeroBuyCfg() {
        Map<Integer, SHeroBuyCfg> buyCfgMap = manager.getHeroBuyCfgMap();

        assertEquals(63, buyCfgMap.size(), "HeroBuyCfg.xml 共 63 条商品");
        SHeroBuyCfg first = buyCfgMap.get(100001);
        assertNotNull(first);
        assertEquals(10001, first.heroID, "商品 100001 解锁英雄 10001");
        assertEquals(-1L, first.useTimeSpan, "永久英雄的 Time 为 -1");
    }

    @Test
    @DisplayName("免费英雄 SHALL 可从 HeroBuyCfg 判定（un8ConsumeType=0）")
    void freeHeroCanBeResolved() {
        List<Integer> freeHeroIds = manager.freeHeroIds();

        assertFalse(freeHeroIds.isEmpty(), "HeroBuyCfg 中应存在免费英雄条目");
        assertTrue(freeHeroIds.contains(10002), "示例数据里 10002 为免费英雄");
    }

    @Test
    @DisplayName("HeroClientMatchMap SHALL 提供 heroID 到商品配置的反查")
    void heroClientMatchMapBuilt() {
        Map<Integer, SHeroBuyCfg> matchMap = manager.getHeroClientMatchMap();

        assertFalse(matchMap.isEmpty(), "反查表不应为空");
        assertNotNull(matchMap.get(10001), "英雄 10001 应能反查到商品配置");
    }

    @Test
    @DisplayName("HeroChooseCfg SHALL 加载 22 条展示配置")
    void loadsHeroChooseCfg() {
        Map<Integer, SHeroChooseCfg> chooseCfgMap = manager.getHeroChooseCfgMap();

        assertEquals(22, chooseCfgMap.size(), "HeroChooseCfg.xml 与 HeroCfg 同为 22 条");
        SHeroChooseCfg cfg = chooseCfgMap.get(19999);
        assertNotNull(cfg);
        assertEquals("破灭之剑", cfg.nameCh);
    }
}
