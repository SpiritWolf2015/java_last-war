package com.gzc.just.play.last.war.sceneserver.goods;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

/**
 * 物品管理系统测试
 * 测试范围：物品注册、查询、分类等
 */
@DisplayName("物品管理系统测试")
public class GoodsManagerTest {

    private GoodsManager goodsManager;

    @BeforeEach
    void setUp() {
        goodsManager = new GoodsManager();
    }

    @Test
    @DisplayName("注册物品")
    void testRegisterGoods() {
        Goods goods = new Goods(1, "魔剑", 100);
        goodsManager.registerGoods(goods);
        assertThat(goodsManager.getGoodsCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("查询物品")
    void testQueryGoods() {
        Goods goods = new Goods(1, "魔剑", 100);
        goodsManager.registerGoods(goods);
        Goods found = goodsManager.getGoods(1);
        assertThat(found).isNotNull();
        assertThat(found.getName()).isEqualTo("魔剑");
    }

    @Test
    @DisplayName("分类查询物品")
    void testQueryGoodsByCategory() {
        Goods sword = new Goods(1, "铁剑", 50);
        sword.setCategory("weapon");
        goodsManager.registerGoods(sword);
        
        List<Goods> weapons = goodsManager.getGoodsByCategory("weapon");
        assertThat(weapons).hasSize(1);
    }

    @Test
    @DisplayName("删除物品")
    void testRemoveGoods() {
        Goods goods = new Goods(1, "魔剑", 100);
        goodsManager.registerGoods(goods);
        goodsManager.removeGoods(1);
        assertThat(goodsManager.getGoodsCount()).isEqualTo(0);
    }

    @Test
    @DisplayName("属性过滤")
    void testFilterByAttribute() {
        Goods goods1 = new Goods(1, "传奇剑", 1000);
        goods1.setRarity("legendary");
        Goods goods2 = new Goods(2, "普通剑", 50);
        goods2.setRarity("common");
        
        goodsManager.registerGoods(goods1);
        goodsManager.registerGoods(goods2);
        
        List<Goods> legendary = goodsManager.getGoodsByAttribute("rarity", "legendary");
        assertThat(legendary).hasSize(1);
    }

    @Test
    @DisplayName("获取所有物品")
    void testGetAllGoods() {
        for (int i = 1; i <= 5; i++) {
            Goods goods = new Goods(i, "物品" + i, i * 10);
            goodsManager.registerGoods(goods);
        }
        assertThat(goodsManager.getAllGoods()).hasSize(5);
    }

    @Test
    @DisplayName("按价格排序")
    void testSortByPrice() {
        Goods g1 = new Goods(1, "便宜", 10);
        Goods g2 = new Goods(2, "昂贵", 1000);
        goodsManager.registerGoods(g1);
        goodsManager.registerGoods(g2);
        
        List<Goods> sorted = goodsManager.getGoodsSortedByPrice();
        assertThat(sorted.get(0).getPrice()).isLessThan(sorted.get(1).getPrice());
    }

    @Test
    @DisplayName("按名称搜索")
    void testSearchByName() {
        Goods goods = new Goods(1, "火焰剑", 100);
        goodsManager.registerGoods(goods);
        
        List<Goods> found = goodsManager.searchGoodsByName("火焰");
        assertThat(found).hasSize(1);
    }

    @Test
    @DisplayName("获取稀有物品")
    void testGetRareGoods() {
        Goods rare = new Goods(1, "传说之剑", 5000);
        rare.setRarity("legendary");
        goodsManager.registerGoods(rare);
        
        List<Goods> rareGoods = goodsManager.getRareGoods();
        assertThat(rareGoods).hasSize(1);
    }

    @Test
    @DisplayName("物品存在检查")
    void testGoodsExists() {
        Goods goods = new Goods(1, "魔剑", 100);
        goodsManager.registerGoods(goods);
        assertThat(goodsManager.exists(1)).isTrue();
    }

    @Test
    @DisplayName("物品不存在检查")
    void testGoodsNotExists() {
        assertThat(goodsManager.exists(999)).isFalse();
    }

    @Test
    @DisplayName("统计物品数量")
    void testStatistics() {
        for (int i = 1; i <= 10; i++) {
            Goods goods = new Goods(i, "物品" + i, i * 10);
            goodsManager.registerGoods(goods);
        }
        assertThat(goodsManager.getGoodsCount()).isEqualTo(10);
    }

    @Test
    @DisplayName("获取平均价格")
    void testAveragePrice() {
        goodsManager.registerGoods(new Goods(1, "物品1", 100));
        goodsManager.registerGoods(new Goods(2, "物品2", 200));
        
        double avg = goodsManager.getAveragePrice();
        assertThat(avg).isCloseTo(150.0, within(1.0));
    }

    @Test
    @DisplayName("获取最贵物品")
    void testGetMostExpensive() {
        goodsManager.registerGoods(new Goods(1, "便宜", 100));
        goodsManager.registerGoods(new Goods(2, "昂贵", 1000));
        
        Goods mostExpensive = goodsManager.getMostExpensiveGoods();
        assertThat(mostExpensive.getPrice()).isEqualTo(1000);
    }

    @Test
    @DisplayName("获取最便宜物品")
    void testGetCheapest() {
        goodsManager.registerGoods(new Goods(1, "便宜", 50));
        goodsManager.registerGoods(new Goods(2, "昂贵", 1000));
        
        Goods cheapest = goodsManager.getCheapestGoods();
        assertThat(cheapest.getPrice()).isEqualTo(50);
    }

    @Test
    @DisplayName("物品分类统计")
    void testCategoryStatistics() {
        Goods sword = new Goods(1, "剑", 100);
        sword.setCategory("weapon");
        Goods shield = new Goods(2, "盾", 80);
        shield.setCategory("armor");
        
        goodsManager.registerGoods(sword);
        goodsManager.registerGoods(shield);
        
        assertThat(goodsManager.getGoodsByCategory("weapon")).hasSize(1);
        assertThat(goodsManager.getGoodsByCategory("armor")).hasSize(1);
    }

    @Test
    @DisplayName("价格区间查询")
    void testPriceRangeQuery() {
        goodsManager.registerGoods(new Goods(1, "便宜", 50));
        goodsManager.registerGoods(new Goods(2, "中等", 500));
        goodsManager.registerGoods(new Goods(3, "昂贵", 5000));
        
        List<Goods> mid = goodsManager.getGoodsByPriceRange(100, 1000);
        assertThat(mid).hasSize(1);
    }

    @Test
    @DisplayName("清空所有物品")
    void testClearAllGoods() {
        goodsManager.registerGoods(new Goods(1, "物品1", 100));
        goodsManager.registerGoods(new Goods(2, "物品2", 200));
        goodsManager.clearAllGoods();
        assertThat(goodsManager.getGoodsCount()).isEqualTo(0);
    }
}
