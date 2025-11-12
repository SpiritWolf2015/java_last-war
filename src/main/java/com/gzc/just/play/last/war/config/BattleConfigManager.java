package com.gzc.just.play.last.war.config;

import com.gzc.just.play.last.war.game.Buff;
import com.gzc.just.play.last.war.config.SkillEffectConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 战斗配置管理器
 */
@Component
public class BattleConfigManager {
    private static final Logger logger = LoggerFactory.getLogger(BattleConfigManager.class);
    
    // 配置缓存
    private static final Map<Integer, BuffConfig> buffConfigMap = new ConcurrentHashMap<>();
    private static final Map<Integer, SkillEffectConfig> skillEffectConfigMap = new ConcurrentHashMap<>();
    private static final Map<Integer, SkillConfig> skillConfigMap = new ConcurrentHashMap<>();
    private static final Map<Integer, GoodsConfig> goodsConfigMap = new ConcurrentHashMap<>();
    private static final Map<Integer, HeroConfig> heroConfigMap = new ConcurrentHashMap<>();
    private static final Map<Integer, MapConfig> mapConfigMap = new ConcurrentHashMap<>();
    
    @PostConstruct
    public void init() {
        loadConfigs();
    }
    
    /**
     * 加载配置
     */
    private void loadConfigs() {
        // 这里应该从配置文件或数据库加载配置
        // 为了简化，我们创建一些默认配置
        
        loadBuffConfigs();
        loadSkillConfigs();
        loadSkillEffectConfigs();
        loadGoodsConfigs();
        loadHeroConfigs();
        loadMapConfigs();
        
        logger.info("Loaded all battle configurations");
    }
    
    /**
     * 加载Buff配置
     */
    private void loadBuffConfigs() {
        // 示例Buff配置
        BuffConfig stunBuff = new BuffConfig(1001, "眩晕", 2000, false, false);
        buffConfigMap.put(1001, stunBuff);
        
        BuffConfig speedBuff = new BuffConfig(1002, "加速", 5000, true, false);
        buffConfigMap.put(1002, speedBuff);
        
        // 更多Buff配置...
    }
    
    /**
     * 加载技能配置
     */
    private void loadSkillConfigs() {
        // 示例技能配置
        SkillConfig basicAttack = new SkillConfig(1, "普通攻击", 0, 0, 0, 0, 600, 0, false);
        skillConfigMap.put(1, basicAttack);
        
        SkillConfig fireball = new SkillConfig(1001, "火球术", 1000, 500, 2000, 50, 800, 6000, true);
        skillConfigMap.put(1001, fireball);
        
        // 更多技能配置...
    }
    
    /**
     * 加载技能效果配置
     */
    private void loadSkillEffectConfigs() {
        // 示例技能效果配置
        SkillEffectConfig damageEffect = new SkillEffectConfig(1, "直接伤害", 0, true);
        skillEffectConfigMap.put(1, damageEffect);
        
        SkillEffectConfig stunEffect = new SkillEffectConfig(2, "眩晕", 2000, false);
        skillEffectConfigMap.put(2, stunEffect);
        
        // 更多技能效果配置...
    }
    
    /**
     * 加载物品配置
     */
    private void loadGoodsConfigs() {
        // 示例物品配置
        GoodsConfig healthPotion = new GoodsConfig(1001, "生命药水", 50, 0, 100);
        goodsConfigMap.put(1001, healthPotion);
        
        GoodsConfig manaPotion = new GoodsConfig(1002, "魔法药水", 50, 0, 100);
        goodsConfigMap.put(1002, manaPotion);
        
        // 更多物品配置...
    }
    
    /**
     * 加载英雄配置
     */
    private void loadHeroConfigs() {
        // 示例英雄配置
        HeroConfig warrior = new HeroConfig(1001, "战士", 600, 0, 60, 30, 300, 0);
        heroConfigMap.put(1001, warrior);
        
        HeroConfig mage = new HeroConfig(1002, "法师", 400, 0, 40, 20, 320, 0);
        heroConfigMap.put(1002, mage);
        
        // 更多英雄配置...
    }
    
    /**
     * 加载地图配置
     */
    private void loadMapConfigs() {
        // 示例地图配置
        MapConfig summonersRift = new MapConfig(1, "召唤师峡谷", 10000, 10000, 10, 10);
        mapConfigMap.put(1, summonersRift);
        
        // 更多地图配置...
    }
    
    /**
     * 获取Buff配置
     */
    public static BuffConfig getBuffConfig(int buffId) {
        return buffConfigMap.get(buffId);
    }
    
    /**
     * 获取技能效果配置
     */
    public static SkillEffectConfig getSkillEffectConfig(int effectId) {
        return skillEffectConfigMap.get(effectId);
    }
    
    /**
     * 获取技能配置
     */
    public static SkillConfig getSkillConfig(int skillId) {
        return skillConfigMap.get(skillId);
    }
    
    /**
     * 获取物品配置
     */
    public static GoodsConfig getGoodsConfig(int goodsId) {
        return goodsConfigMap.get(goodsId);
    }
    
    /**
     * 获取英雄配置
     */
    public static HeroConfig getHeroConfig(int heroId) {
        return heroConfigMap.get(heroId);
    }
    
    /**
     * 获取地图配置
     */
    public static MapConfig getMapConfig(int mapId) {
        return mapConfigMap.get(mapId);
    }
}