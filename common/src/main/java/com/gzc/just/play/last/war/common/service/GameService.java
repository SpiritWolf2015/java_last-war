package com.gzc.just.play.last.war.common.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 游戏服务
 * 提供核心游戏功能
 */
@Service
public class GameService {
    
    private static final Logger log = LoggerFactory.getLogger(GameService.class);
    
    // 玩家数据缓存
    private final ConcurrentHashMap<Long, Player> playerData = new ConcurrentHashMap<>();
    
    // 游戏配置
    private final Map<String, Object> gameConfig = new ConcurrentHashMap<>();
    
    /**
     * 获取玩家数据
     * @param playerId 玩家ID
     * @return 玩家数据
     */
    public Player getPlayer(Long playerId) {
        return playerData.get(playerId);
    }
    
    /**
     * 保存玩家数据
     * @param player 玩家数据
     */
    public void savePlayer(Player player) {
        playerData.put(player.getId(), player);
        log.debug("Saved player data for ID: {}", player.getId());
    }
    
    /**
     * 获取游戏配置
     * @param key 配置键
     * @return 配置值
     */
    @SuppressWarnings("unchecked")
    public <T> T getConfig(String key, Class<T> type) {
        Object value = gameConfig.get(key);
        if (value != null && type.isInstance(value)) {
            return (T) value;
        }
        return null;
    }
    
    /**
     * 设置游戏配置
     * @param key 配置键
     * @param value 配置值
     */
    public void setConfig(String key, Object value) {
        gameConfig.put(key, value);
        log.info("Updated game config: {} = {}", key, value);
    }
    
    /**
     * 创建新玩家
     * @param playerId 玩家ID
     * @param name 玩家名
     * @return 新建的玩家对象
     */
    public Player createPlayer(Long playerId, String name) {
        Player player = new Player(playerId, name);
        savePlayer(player);
        log.info("Created new player: ID={}, Name={}", playerId, name);
        return player;
    }
    
    /**
     * 通知玩家
     * @param playerId 玩家ID
     * @param data 通知数据
     */
    public void notifyPlayer(Long playerId, Map<String, Object> data) {
        Player player = getPlayer(playerId);
        if (player != null) {
            // 真实实现中，这里应该向玩家客户端发送消息
            log.info("Notified player {}: {}", playerId, data);
        }
    }
    
    /**
     * 玩家实体类
     */
    public static class Player {
        private final Long id;
        private final String name;
        private int level;
        private long experience;
        private int health;
        private int maxHealth;
        private int attack;
        private int defense;
        private long lastOnlineTime;
        
        public Player(Long id, String name) {
            this.id = id;
            this.name = name;
            this.level = 1;
            this.experience = 0;
            this.health = 100;
            this.maxHealth = 100;
            this.attack = 10;
            this.defense = 5;
            this.lastOnlineTime = System.currentTimeMillis();
        }
        
        public Long getId() {
            return id;
        }
        
        public String getName() {
            return name;
        }
        
        public int getLevel() {
            return level;
        }
        
        public void setLevel(int level) {
            this.level = Math.max(1, level);
        }
        
        public long getExperience() {
            return experience;
        }
        
        public void setExperience(long experience) {
            this.experience = Math.max(0, experience);
        }
        
        public int getHealth() {
            return health;
        }
        
        public void setHealth(int health) {
            this.health = Math.max(0, Math.min(health, maxHealth));
        }
        
        public int getMaxHealth() {
            return maxHealth;
        }
        
        public void setMaxHealth(int maxHealth) {
            this.maxHealth = Math.max(1, maxHealth);
            if (health > maxHealth) {
                health = maxHealth;
            }
        }
        
        public int getAttack() {
            return attack;
        }
        
        public void setAttack(int attack) {
            this.attack = Math.max(1, attack);
        }
        
        public int getDefense() {
            return defense;
        }
        
        public void setDefense(int defense) {
            this.defense = Math.max(0, defense);
        }
        
        public long getLastOnlineTime() {
            return lastOnlineTime;
        }
        
        public void setLastOnlineTime(long lastOnlineTime) {
            this.lastOnlineTime = lastOnlineTime;
        }
        
        /**
         * 增加经验
         * @param amount 经验值
         */
        public void addExperience(long amount) {
            this.experience += amount;
            checkLevelUp();
        }
        
        /**
         * 检查是否升级
         */
        private void checkLevelUp() {
            int requiredExp = calculateRequiredExp(level);
            if (experience >= requiredExp) {
                level++;
                experience -= requiredExp;
                maxHealth += 10;
                health = maxHealth;
                attack += 2;
                defense += 1;
            }
        }
        
        /**
         * 计算升级所需经验
         * @param level 等级
         * @return 所需经验
         */
        private int calculateRequiredExp(int level) {
            return level * 100 + level * level * 10; // Simple formula
        }
        
        /**
         * 恢复生命值
         * @param amount 恢复量
         */
        public void heal(int amount) {
            health = Math.min(health + amount, maxHealth);
        }
        
        /**
         * 受到伤害
         * @param damage 伤害值
         * @return 实际伤害值
         */
        public int takeDamage(int damage) {
            int actualDamage = Math.max(1, damage - defense / 2); // Defense reduces damage
            health = Math.max(0, health - actualDamage);
            return actualDamage;
        }
        
        /**
         * 判断是否存活
         * @return 是否存活
         */
        public boolean isAlive() {
            return health > 0;
        }
    }
}