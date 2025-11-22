package com.gzc.just.play.last.war.testclient.config;

import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 游戏配置管理器 - 对应C++的CfgMgr
 * 
 * 主要职责:
 * 1. 加载游戏配置(英雄、技能、物品等)
 * 2. 提供配置查询接口
 * 3. 管理配置的生命周期
 */
public class GameConfigManager {
    private static final Logger logger = LoggerFactory.getLogger(GameConfigManager.class);
    private static final GameConfigManager INSTANCE = new GameConfigManager();
    
    // 英雄配置
    private Map<Integer, HeroConfig> heroConfigs = new HashMap<>();
    
    // 技能配置
    private Map<Integer, SkillConfig> skillConfigs = new HashMap<>();
    
    // 物品配置
    private Map<Integer, GoodsConfig> goodsConfigs = new HashMap<>();
    
    // 地图配置
    private Map<Integer, MapConfig> mapConfigs = new HashMap<>();
    
    // NPC配置
    private Map<Integer, NPCConfig> npcConfigs = new HashMap<>();
    
    // 其他配置
    private Map<String, Object> otherConfigs = new HashMap<>();
    
    private volatile boolean initialized = false;
    
    private GameConfigManager() {
    }
    
    public static GameConfigManager getInstance() {
        return INSTANCE;
    }
    
    /**
     * 初始化配置
     */
    public synchronized int initialize() {
        if (initialized) {
            logger.warn("GameConfigManager already initialized");
            return 0;
        }
        
        try {
            // 加载各类配置
            loadHeroConfigs();
            loadSkillConfigs();
            loadGoodsConfigs();
            loadMapConfigs();
            loadNPCConfigs();
            
            initialized = true;
            logger.info("GameConfigManager initialized successfully");
            logger.info("Loaded {} heroes, {} skills, {} goods, {} maps, {} npcs",
                heroConfigs.size(), skillConfigs.size(), goodsConfigs.size(),
                mapConfigs.size(), npcConfigs.size());
            
            return 0;
        } catch (Exception e) {
            logger.error("Failed to initialize GameConfigManager", e);
            return -1;
        }
    }
    
    /**
     * 卸载配置
     */
    public synchronized void uninitialize() {
        heroConfigs.clear();
        skillConfigs.clear();
        goodsConfigs.clear();
        mapConfigs.clear();
        npcConfigs.clear();
        otherConfigs.clear();
        initialized = false;
        logger.info("GameConfigManager uninitialized");
    }
    
    // ==================== 英雄配置 ====================
    
    private void loadHeroConfigs() {
        // TODO: 实际从配置文件加载
        HeroConfig hero1 = new HeroConfig(1, "剑士", 1000, 500, 100, 50);
        HeroConfig hero2 = new HeroConfig(2, "法师", 800, 1000, 80, 80);
        HeroConfig hero3 = new HeroConfig(3, "弓手", 600, 400, 120, 60);
        
        heroConfigs.put(1, hero1);
        heroConfigs.put(2, hero2);
        heroConfigs.put(3, hero3);
    }
    
    public HeroConfig getHeroConfig(int heroId) {
        return heroConfigs.get(heroId);
    }
    
    public Collection<HeroConfig> getAllHeroConfigs() {
        return new ArrayList<>(heroConfigs.values());
    }
    
    // ==================== 技能配置 ====================
    
    private void loadSkillConfigs() {
        // TODO: 实际从配置文件加载
        SkillConfig skill1 = new SkillConfig(1, "普通攻击", 0, 1000);
        SkillConfig skill2 = new SkillConfig(2, "冲锋", 100, 3000);
        SkillConfig skill3 = new SkillConfig(3, "大招", 500, 10000);
        
        skillConfigs.put(1, skill1);
        skillConfigs.put(2, skill2);
        skillConfigs.put(3, skill3);
    }
    
    public SkillConfig getSkillConfig(int skillId) {
        return skillConfigs.get(skillId);
    }
    
    public Collection<SkillConfig> getAllSkillConfigs() {
        return new ArrayList<>(skillConfigs.values());
    }
    
    // ==================== 物品配置 ====================
    
    private void loadGoodsConfigs() {
        // TODO: 实际从配置文件加载
        GoodsConfig goods1 = new GoodsConfig(1, "长剑", 100, 50);
        GoodsConfig goods2 = new GoodsConfig(2, "魔法棒", 150, 80);
        GoodsConfig goods3 = new GoodsConfig(3, "防御盔甲", 200, 100);
        
        goodsConfigs.put(1, goods1);
        goodsConfigs.put(2, goods2);
        goodsConfigs.put(3, goods3);
    }
    
    public GoodsConfig getGoodsConfig(int goodsId) {
        return goodsConfigs.get(goodsId);
    }
    
    public Collection<GoodsConfig> getAllGoodsConfigs() {
        return new ArrayList<>(goodsConfigs.values());
    }
    
    // ==================== 地图配置 ====================
    
    private void loadMapConfigs() {
        // TODO: 实际从配置文件加载
        MapConfig map1 = new MapConfig(1, "峡谷之战", 100, 100);
        MapConfig map2 = new MapConfig(2, "水晶之争", 200, 200);
        
        mapConfigs.put(1, map1);
        mapConfigs.put(2, map2);
    }
    
    public MapConfig getMapConfig(int mapId) {
        return mapConfigs.get(mapId);
    }
    
    public Collection<MapConfig> getAllMapConfigs() {
        return new ArrayList<>(mapConfigs.values());
    }
    
    // ==================== NPC配置 ====================
    
    private void loadNPCConfigs() {
        // TODO: 实际从配置文件加载
        NPCConfig npc1 = new NPCConfig(1, "商人", 1, 500, 200);
        NPCConfig npc2 = new NPCConfig(2, "守卫", 2, 1000, 300);
        
        npcConfigs.put(1, npc1);
        npcConfigs.put(2, npc2);
    }
    
    public NPCConfig getNPCConfig(int npcId) {
        return npcConfigs.get(npcId);
    }
    
    public Collection<NPCConfig> getAllNPCConfigs() {
        return new ArrayList<>(npcConfigs.values());
    }
    
    // ==================== 配置类 ====================
    
    /**
     * 英雄配置
     */
    public static class HeroConfig {
        public final int heroId;
        public final String heroName;
        public final int maxHp;
        public final int maxMp;
        public final int attack;
        public final int defense;
        
        public HeroConfig(int heroId, String heroName, int maxHp, int maxMp, int attack, int defense) {
            this.heroId = heroId;
            this.heroName = heroName;
            this.maxHp = maxHp;
            this.maxMp = maxMp;
            this.attack = attack;
            this.defense = defense;
        }
    }
    
    /**
     * 技能配置
     */
    public static class SkillConfig {
        public final int skillId;
        public final String skillName;
        public final int manaCost;
        public final int cooldown;
        
        public SkillConfig(int skillId, String skillName, int manaCost, int cooldown) {
            this.skillId = skillId;
            this.skillName = skillName;
            this.manaCost = manaCost;
            this.cooldown = cooldown;
        }
    }
    
    /**
     * 物品配置
     */
    public static class GoodsConfig {
        public final int goodsId;
        public final String goodsName;
        public final int price;
        public final int attribute;
        
        public GoodsConfig(int goodsId, String goodsName, int price, int attribute) {
            this.goodsId = goodsId;
            this.goodsName = goodsName;
            this.price = price;
            this.attribute = attribute;
        }
    }
    
    /**
     * 地图配置
     */
    public static class MapConfig {
        public final int mapId;
        public final String mapName;
        public final int width;
        public final int height;
        
        public MapConfig(int mapId, String mapName, int width, int height) {
            this.mapId = mapId;
            this.mapName = mapName;
            this.width = width;
            this.height = height;
        }
    }
    
    /**
     * NPC配置
     */
    public static class NPCConfig {
        public final int npcId;
        public final String npcName;
        public final int type;
        public final int hp;
        public final int attack;
        
        public NPCConfig(int npcId, String npcName, int type, int hp, int attack) {
            this.npcId = npcId;
            this.npcName = npcName;
            this.type = type;
            this.hp = hp;
            this.attack = attack;
        }
    }
    
    public boolean isInitialized() {
        return initialized;
    }
}
