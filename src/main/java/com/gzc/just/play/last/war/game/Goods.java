package com.gzc.just.play.last.war.game;

import com.gzc.just.play.last.war.config.GoodsConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 物品类
 */
public class Goods {
    private static final Logger logger = LoggerFactory.getLogger(Goods.class);
    
    private final GoodsConfig config;
    private final Hero owner;
    
    private int count = 1;
    private GoodsState state = GoodsState.FREE;
    private boolean isSpecific = false;
    private boolean isComposing = false;
    private Skill skill; // 如果是技能物品
    
    public Goods(GoodsConfig config, Hero owner) {
        this.config = config;
        this.owner = owner;
    }
    
    /**
     * 使用物品
     */
    public boolean use() {
        if (state != GoodsState.FREE) {
            return false;
        }
        
        // 根据物品类型执行不同的效果
        switch (config.getId()) {
            case 1001: // 生命药水
                int hpAmount = 200;
                owner.changeCurHp(owner, HpMpChangeReason.ITEM, hpAmount, 0, EffectType.HEALTH_REGEN);
                break;
                
            case 1002: // 魔法药水
                int mpAmount = 100;
                owner.changeCurMp(owner, HpMpChangeReason.ITEM, mpAmount);
                break;
                
            // 更多物品类型...
        }
        
        // 减少数量
        count--;
        
        // 如果数量为0，移除物品
        if (count <= 0) {
            owner.getGoods().remove(config.getId());
            return false; // 物品已用完
        }
        
        // 发送物品变化消息
        owner.sendGoodsChangeToClient(GoodsOp.OVERLAP_CHANGE, this);
        
        return true;
    }
    
    /**
     * 合成物品
     */
    public boolean compose() {
        if (isComposing) {
            return false;
        }
        
        isComposing = true;
        state = GoodsState.COMPOSING;
        
        // 发送物品变化消息
        owner.sendGoodsChangeToClient(GoodsOp.COMPOSE, this);
        
        // 模拟合成过程，实际应该从配置中获取合成时间
        owner.getBattle().addDelayMessage(() -> {
            // 合成完成
            finishComposing();
        }, 3000); // 3秒合成时间
        
        return true;
    }
    
    /**
     * 完成合成
     */
    private void finishComposing() {
        isComposing = false;
        state = GoodsState.FREE;
        
        // 这里应该根据合成规则生成新物品
        // 为了简化，我们假设合成了一个新物品
        int newGoodsId = config.getId() + 1000; // 新物品ID
        owner.buyGoods(newGoodsId);
        
        // 移除原料物品
        owner.getGoods().remove(config.getId());
    }
    
    /**
     * 取消合成
     */
    public boolean cancelCompose() {
        if (!isComposing) {
            return false;
        }
        
        isComposing = false;
        state = GoodsState.FREE;
        
        // 发送物品变化消息
        owner.sendGoodsChangeToClient(GoodsOp.OVERLAP_CHANGE, this);
        
        return true;
    }
    
    /**
     * 出售物品
     */
    public int sell() {
        // 获取出售价格
        int sellPrice = config.getSellPrice() * count;
        
        // 增加金币
        owner.setGold(owner.getGold() + sellPrice);
        
        // 移除物品
        owner.getGoods().remove(config.getId());
        
        return sellPrice;
    }
    
    // Getters and Setters
    public GoodsConfig getConfig() {
        return config;
    }
    
    public Hero getOwner() {
        return owner;
    }
    
    public int getCount() {
        return count;
    }
    
    public void setCount(int count) {
        this.count = count;
    }
    
    public void addCount(int amount) {
        this.count += amount;
    }
    
    public GoodsState getState() {
        return state;
    }
    
    public void setState(GoodsState state) {
        this.state = state;
    }
    
    public boolean isSpecific() {
        return isSpecific;
    }
    
    public void setSpecific(boolean specific) {
        isSpecific = specific;
    }
    
    public boolean isComposing() {
        return isComposing;
    }
    
    public void setComposing(boolean composing) {
        isComposing = composing;
    }
    
    public Skill getSkill() {
        return skill;
    }
    
    public void setSkill(Skill skill) {
        this.skill = skill;
    }
    
    public int getId() {
        return config.getId();
    }
    
    public String getName() {
        return config.getName();
    }
    
    public int getPrice() {
        return config.getPrice();
    }
    
    public int getSellPrice() {
        return config.getSellPrice();
    }
    
    public int getMaxStack() {
        return config.getMaxStack();
    }
}

/**
 * 物品状态枚举
 */
enum GoodsState {
    FREE(0, "空闲"),
    COOLDOWN(1, "冷却中"),
    COMPOSING(2, "合成中"),
    LOCKED(3, "锁定");
    
    private final int value;
    private final String description;
    
    GoodsState(int value, String description) {
        this.value = value;
        this.description = description;
    }
    
    public int getValue() {
        return value;
    }
    
    public String getDescription() {
        return description;
    }
    
    public static GoodsState fromValue(int value) {
        for (GoodsState state : values()) {
            if (state.value == value) {
                return state;
            }
        }
        return FREE; // 默认空闲
    }
}

