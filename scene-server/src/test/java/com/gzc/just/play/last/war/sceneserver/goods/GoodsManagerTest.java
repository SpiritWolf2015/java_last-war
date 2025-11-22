package com.gzc.just.play.last.war.sceneserver.goods;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.*;

/**
 * GoodsManager 物品管理器测试
 * 
 * 测试物品的注册、查询、分类等功能
 * 
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-11-22
 */
@DisplayName("GoodsManager 物品管理系统测试")
class GoodsManagerTest {
    
    private GoodsManager goodsManager;
    private GoodsConfig testGoods;
    
    @BeforeEach
    void setUp() {
        goodsManager = new GoodsManager();
        
        testGoods = new GoodsConfig();
        testGoods.setGoodsId(1);
        testGoods.setName("木剑");
        testGoods.setGoodsType(GoodsType.WEAPON);
        testGoods.setLevel(1);
        testGoods.setRarity("COMMON");
        testGoods.setTradeable(true);
        testGoods.setSellable(true);
    }
    
    @Test
    @DisplayName("注册物品")
    void testRegisterGoods() {
        goodsManager.registerGoods(testGoods);
        
        assertThat(goodsManager.getGoodsCount()).isEqualTo(1);
        assertThat(goodsManager.hasGoods(1)).isTrue();
    }
    
    @Test
    @DisplayName("注册null物品不起作用")
    void testRegisterNullGoods() {
        goodsManager.registerGoods(null);
        
        assertThat(goodsManager.getGoodsCount()).isEqualTo(0);
    }
    
    @Test
    @DisplayName("无法重复注册物品")
    void testRegisterDuplicateGoods() {
        goodsManager.registerGoods(testGoods);
        goodsManager.registerGoods(testGoods);
        
        assertThat(goodsManager.getGoodsCount()).isEqualTo(1);
    }
    
    @Test
    @DisplayName("获取物品")
    void testGetGoods() {
        goodsManager.registerGoods(testGoods);
        
        GoodsConfig goods = goodsManager.getGoods(1);
        
        assertThat(goods).isNotNull();
        assertThat(goods.getName()).isEqualTo("木剑");
    }
    
    @Test
    @DisplayName("获取不存在的物品返回null")
    void testGetNonExistentGoods() {
        GoodsConfig goods = goodsManager.getGoods(999);
        
        assertThat(goods).isNull();
    }
    
    @Test
    @DisplayName("检查物品是否存在")
    void testHasGoods() {
        goodsManager.registerGoods(testGoods);
        
        assertThat(goodsManager.hasGoods(1)).isTrue();
        assertThat(goodsManager.hasGoods(999)).isFalse();
    }
    
    @Test
    @DisplayName("获取所有物品")
    void testGetAllGoods() {
        GoodsConfig goods2 = new GoodsConfig();
        goods2.setGoodsId(2);
        goods2.setName("铁剑");
        
        goodsManager.registerGoods(testGoods);
        goodsManager.registerGoods(goods2);
        
        Collection<GoodsConfig> all = goodsManager.getAllGoods();
        
        assertThat(all).hasSize(2);
    }
    
    @Test
    @DisplayName("按类型获取物品")
    void testGetGoodsByType() {
        GoodsConfig armor = new GoodsConfig();
        armor.setGoodsId(2);
        armor.setName("布甲");
        armor.setGoodsType(GoodsType.ARMOR);
        
        goodsManager.registerGoods(testGoods);
        goodsManager.registerGoods(armor);
        
        List<GoodsConfig> weapons = goodsManager.getGoodsByType(GoodsType.WEAPON);
        
        assertThat(weapons).hasSize(1);
        assertThat(weapons.get(0).getName()).isEqualTo("木剑");
    }
    
    @Test
    @DisplayName("按等级获取物品")
    void testGetGoodsByLevel() {
        GoodsConfig levelGoods = new GoodsConfig();
        levelGoods.setGoodsId(2);
        levelGoods.setName("钢剑");
        levelGoods.setLevel(5);
        
        goodsManager.registerGoods(testGoods);
        goodsManager.registerGoods(levelGoods);
        
        List<GoodsConfig> level1Goods = goodsManager.getGoodsByLevel(1);
        
        assertThat(level1Goods).hasSize(1);
    }
    
    @Test
    @DisplayName("按稀有度获取物品")
    void testGetGoodsByRarity() {
        GoodsConfig rareGoods = new GoodsConfig();
        rareGoods.setGoodsId(2);
        rareGoods.setName("传奇剑");
        rareGoods.setRarity("RARE");
        
        goodsManager.registerGoods(testGoods);
        goodsManager.registerGoods(rareGoods);
        
        List<GoodsConfig> common = goodsManager.getGoodsByRarity("COMMON");
        
        assertThat(common).hasSize(1);
    }
    
    @Test
    @DisplayName("获取可交易物品")
    void testGetTradeableGoods() {
        GoodsConfig untradeable = new GoodsConfig();
        untradeable.setGoodsId(2);
        untradeable.setName("绑定剑");
        untradeable.setTradeable(false);
        
        goodsManager.registerGoods(testGoods);
        goodsManager.registerGoods(untradeable);
        
        List<GoodsConfig> tradeable = goodsManager.getTradeableGoods();
        
        assertThat(tradeable).hasSize(1);
    }
    
    @Test
    @DisplayName("获取可售卖物品")
    void testGetSellableGoods() {
        GoodsConfig unsellable = new GoodsConfig();
        unsellable.setGoodsId(2);
        unsellable.setName("任务物品");
        unsellable.setSellable(false);
        
        goodsManager.registerGoods(testGoods);
        goodsManager.registerGoods(unsellable);
        
        List<GoodsConfig> sellable = goodsManager.getSellableGoods();
        
        assertThat(sellable).hasSize(1);
    }
    
    @Test
    @DisplayName("清除所有物品")
    void testClearAllGoods() {
        goodsManager.registerGoods(testGoods);
        goodsManager.clearAllGoods();
        
        assertThat(goodsManager.getGoodsCount()).isEqualTo(0);
    }
    
    @Test
    @DisplayName("获取物品摘要")
    void testGetGoodsSummary() {
        goodsManager.registerGoods(testGoods);
        
        String summary = goodsManager.getGoodsSummary();
        
        assertThat(summary).contains("物品库摘要");
        assertThat(summary).contains("总物品数");
    }
}
