package com.gzc.just.play.last.war.common.inventory;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 背包管理器
 */
@Component
public class InventoryManager {
    
    private static final Logger log = LoggerFactory.getLogger(InventoryManager.class);
    
    // 玩家背包缓存
    private final ConcurrentHashMap<Long, Map<Long, Item>> playerInventories = new ConcurrentHashMap<>();

    /**
     * 获取玩家背包
     * @param playerId 玩家ID
     * @return 背包物品映射
     */
    public Map<Long, Item> getPlayerInventory(Long playerId) {
        return playerInventories.computeIfAbsent(playerId, id -> new ConcurrentHashMap<>());
    }

    /**
     * 向背包添加物品
     * @param playerId 玩家ID
     * @param item 物品对象
     * @return 是否添加成功
     */
    public boolean addItem(Long playerId, Item item) {
        Map<Long, Item> inventory = getPlayerInventory(playerId);
        
        // 检查背包是否还有空间
        if (inventory.size() >= getMaxInventorySize()) {
            log.warn("Player {} inventory is full, cannot add item {}", playerId, item.getId());
            return false;
        }
        
        // 检查物品是否已存在
        if (inventory.containsKey(item.getId())) {
            // 叠加物品
            Item existingItem = inventory.get(item.getId());
            if (existingItem.canStack(item)) {
                existingItem.setCount(existingItem.getCount() + item.getCount());
                log.info("Stacked item {} for player {}, new count: {}", 
                        item.getId(), playerId, existingItem.getCount());
                return true;
            } else {
                log.warn("Player {} already has non-stackable item {}", playerId, item.getId());
                return false;
            }
        } else {
            inventory.put(item.getId(), item);
            log.info("Added item {} to player {} inventory, count: {}", 
                     item.getId(), playerId, item.getCount());
            return true;
        }
    }
    
    /**
     * 从背包移除物品
     * @param playerId 玩家ID
     * @param itemId 物品ID
     * @param count 移除数量
     * @return 是否移除成功
     */
    public boolean removeItem(Long playerId, Long itemId, int count) {
        Map<Long, Item> inventory = getPlayerInventory(playerId);
        Item item = inventory.get(itemId);
        
        if (item != null && item.getCount() >= count) {
            item.setCount(item.getCount() - count);
            
            if (item.getCount() == 0) {
                inventory.remove(itemId);
            }
            
            log.info("Removed {} of item {} from player {} inventory, remaining: {}", 
                     count, itemId, playerId, item.getCount());
            return true;
        }
        
        log.warn("Player {} does not have enough of item {}: {}", playerId, itemId, count);
        return false;
    }
    
    /**
     * 使用物品
     * @param playerId 玩家ID
     * @param itemId 物品ID
     * @param quantity 物品数量
     * @param targetId 目标ID
     * @return 是否使用成功
     */
    public boolean useItem(Long playerId, Long itemId, Integer quantity, Long targetId) {
        Map<Long, Item> inventory = getPlayerInventory(playerId);
        Item item = inventory.get(itemId);
        
        if (item != null && item.getCount() >= quantity) {
            // 简单的物品使用逻辑
            log.info("Player {} used item {} (quantity: {}) on target {}", 
                     playerId, itemId, quantity, targetId);
            
            // 扣减物品数量
            item.setCount(item.getCount() - quantity);
            
            if (item.getCount() == 0) {
                inventory.remove(itemId);
            }
            
            return true;
        }
        
        log.warn("Player {} does not have enough of item {}: {}", playerId, itemId, quantity);
        return false;
    }
    
    /**
     * 检查物品数量是否足够
     * @param playerId 玩家ID
     * @param itemId 物品ID
     * @param count 需要的数量
     * @return 物品数量是否足够
     */
    public boolean hasItem(Long playerId, Long itemId, int count) {
        Map<Long, Item> inventory = getPlayerInventory(playerId);
        Item item = inventory.get(itemId);
        return item != null && item.getCount() >= count;
    }
    
    /**
     * 获取背包容量上限
     * @return 背包容量上限
     */
    private int getMaxInventorySize() {
        return 100; // Default inventory size
    }
    
    /**
     * 物品实体类
     */
    public static class Item {
        private final Long id;
        private final String name;
        private final Integer stackLimit;
        private int count;
        
        public Item(Long id, String name, int count, Integer stackLimit) {
            this.id = id;
            this.name = name;
            this.count = count;
            this.stackLimit = stackLimit != null ? stackLimit : 999;
        }
        
        public Long getId() {
            return id;
        }
        
        public String getName() {
            return name;
        }
        
        public int getCount() {
            return count;
        }
        
        public void setCount(int count) {
            this.count = Math.max(0, count);
        }
        
        public Integer getStackLimit() {
            return stackLimit;
        }
        
        /**
         * 判断是否可与另一个物品叠加
         * @param other 另一个物品
         * @return 是否可叠加
         */
        public boolean canStack(Item other) {
            return id.equals(other.getId()) && (count + other.getCount()) <= stackLimit;
        }
    }
}