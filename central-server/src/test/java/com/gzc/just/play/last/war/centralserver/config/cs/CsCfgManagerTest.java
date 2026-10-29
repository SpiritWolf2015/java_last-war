package com.gzc.just.play.last.war.centralserver.config.cs;

import com.gzc.just.play.last.war.common.config.cs.SGoodsCfg;
import com.gzc.just.play.last.war.common.config.cs.SHeroCfg;
import com.gzc.just.play.last.war.common.config.cs.SNPCCfg;
import com.gzc.just.play.last.war.common.config.cs.SRobotAICfg;
import com.gzc.just.play.last.war.common.config.cs.SRobotAIPathCfg;
import com.gzc.just.play.last.war.common.config.cs.SShopCfg;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 移植 C++ CSCfgMgr 的配置加载回归测试（四张主表）。
 */
@DisplayName("CsCfgManager：HeroCfg / NPCCfg / GoodsCfg / ShopCfg 加载")
class CsCfgManagerTest {

    private static CsCfgManager manager;

    @BeforeAll
    static void loadAll() {
        manager = new CsCfgManager();
        manager.init();
    }

    @Test
    @DisplayName("HeroCfg SHALL 加载 22 个英雄（eOT 10001-10019/10021/10022/19999）")
    void loadsAllHeroCfgs() {
        Map<Integer, SHeroCfg> heroes = manager.getHeroCfgMap();

        assertEquals(22, heroes.size(), "HeroCfg.xml 共 22 条英雄配置");
        for (Integer eot : new int[]{10001, 10010, 10019, 10021, 10022, 19999}) {
            assertTrue(heroes.containsKey(eot), "应包含英雄 eOT=" + eot);
        }
    }

    @Test
    @DisplayName("HeroCfg 字段 SHALL 与 XML 一致（以 19999 破灭之剑为例）")
    void heroFieldsMatchXml() {
        SHeroCfg hero = manager.getHeroCfgMap().get(19999);
        assertNotNull(hero);

        assertEquals(19999, hero.eOT);
        assertEquals(10, hero.baseExp);
        assertEquals(10, hero.expGrowth);
        assertEquals(220, hero.baseFP.phyAttPower);
        assertEquals(120, hero.baseFP.phyDefAbility);
        assertEquals(720, hero.baseFP.moveSpeed);
        assertEquals(1080, hero.baseFP.maxHP);
        assertEquals(560, hero.baseFP.maxMP);
        assertEquals(3000, hero.baseFP.reliveSecond);
        // CP 恢复按千倍换算存储
        assertEquals(0, hero.cpRecover % 1000, "CP 恢复类字段按千倍换算");
    }

    @Test
    @DisplayName("NPCCfg SHALL 加载且不为空，关键字段可用")
    void loadsNpcCfgs() {
        Map<Integer, SNPCCfg> npcs = manager.getNpcCfgMap();

        assertFalse(npcs.isEmpty(), "NPCCfg 不应为空");
        SNPCCfg any = npcs.values().iterator().next();
        assertTrue(any.eOT > 0, "NPC 的 eOT 应大于 0");
    }

    @Test
    @DisplayName("RobotAICfg SHALL 按 Guide/PvE/Match 三种类型各加载一次")
    void loadsRobotAiCfgPerType() {
        List<SRobotAICfg> cfgs = manager.getRobotAICfgs();

        assertFalse(cfgs.isEmpty(), "RobotAICfg 不应为空");
        long types = cfgs.stream().map(cfg -> cfg.aiType).distinct().count();
        assertEquals(3, types, "应包含三种 AI 类型");
        assertEquals(cfgs.size() / 3 * 3, cfgs.size(), "条目数应为单份配置的 3 倍");
    }

    @Test
    @DisplayName("RobotAIPathCfg SHALL 加载路径点")
    void loadsRobotAiPathCfg() {
        Map<Integer, SRobotAIPathCfg> paths = manager.getRobotAIPathCfgMap();

        assertFalse(paths.isEmpty(), "RobotPath 不应为空");
        SRobotAIPathCfg any = paths.values().iterator().next();
        assertTrue(any.mapID > 0, "路径点应有地图 id");
    }

    @Test
    @DisplayName("GoodsCfg SHALL 由 ItemCfg 与 CombineCfg 共同构成")
    void loadsGoodsCfgs() {
        Map<Integer, SGoodsCfg> goods = manager.getGoodsCfgMap();

        assertFalse(goods.isEmpty(), "GoodsCfg 不应为空");
        boolean anyCompose = false;
        for (SGoodsCfg cfg : goods.values()) {
            if (cfg.compose.child1Type > 0) {
                anyCompose = true;
                break;
            }
        }
        assertTrue(anyCompose, "CombineCfg 应至少建立一条合成关系");
    }

    @Test
    @DisplayName("ShopCfg SHALL 加载商店条目")
    void loadsShopCfgs() {
        Map<Integer, SShopCfg> shops = manager.getShopCfgMap();

        assertFalse(shops.isEmpty(), "ShopCfg 不应为空");
        for (SShopCfg shop : shops.values()) {
            assertTrue(shop.eOT > 0, "商店 id 应大于 0");
        }
    }
}
