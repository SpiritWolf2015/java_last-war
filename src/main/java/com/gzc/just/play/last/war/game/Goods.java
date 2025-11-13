package com.gzc.just.play.last.war.game;

import com.gzc.just.play.last.war.config.GoodsConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * ç©åç±?
 */
public class Goods {
    private static final Logger logger = LoggerFactory.getLogger(Goods.class);
    
    private final GoodsConfig config;
    private final Hero owner;
    
    private int count = 1;
    private GoodsState state = GoodsState.FREE;
    private boolean isSpecific = false;
    private boolean isComposing = false;
    private Skill skill; // å¦ææ¯æè½ç©å?
    
    public Goods(GoodsConfig config, Hero owner) {
        this.config = config;
        this.owner = owner;
    }
    
    /**
     * ä½¿ç¨ç©å
     */
    public boolean use() {
        if (state != GoodsState.FREE) {
            return false;
        }
        
        // æ ¹æ®ç©åç±»åæ§è¡ä¸åçææ?
        switch (config.getId()) {
            case 1001: // çå½è¯æ°´
                int hpAmount = 200;
                owner.changeCurHp(owner, HpMpChangeReason.ITEM, hpAmount, 0, EffectType.HEALTH_REGEN);
                break;
                
            case 1002: // é­æ³è¯æ°´
                int mpAmount = 100;
                owner.changeCurMp(owner, HpMpChangeReason.ITEM, mpAmount);
                break;
                
            // æ´å¤ç©åç±»å...
        }
        
        // åå°æ°é
        count--;
        
        // å¦ææ°éä¸?ï¼ç§»é¤ç©å?
        if (count <= 0) {
            owner.getGoods().remove(config.getId());
            return false; // ç©åå·²ç¨å®?
        }
        
        // åéç©åååæ¶æ?
        owner.sendGoodsChangeToClient(GoodsOp.OVERLAP_CHANGE, this);
        
        return true;
    }
    
    /**
     * åæç©å
     */
    public boolean compose() {
        if (isComposing) {
            return false;
        }
        
        isComposing = true;
        state = GoodsState.COMPOSING;
        
        // åéç©åååæ¶æ?
        owner.sendGoodsChangeToClient(GoodsOp.COMPOSE, this);
        
        // æ¨¡æåæè¿ç¨ï¼å®éåºè¯¥ä»éç½®ä¸­è·ååææ¶é?
        owner.getBattle().addDelayMessage(() -> {
            // åæå®æ
            finishComposing();
        }, 3000); // 3ç§åææ¶é?
        
        return true;
    }
    
    /**
     * å®æåæ
     */
    private void finishComposing() {
        isComposing = false;
        state = GoodsState.FREE;
        
        // è¿éåºè¯¥æ ¹æ®åæè§åçææ°ç©å?
        // ä¸ºäºç®åï¼æä»¬åè®¾åæäºä¸ä¸ªæ°ç©å
        int newGoodsId = config.getId() + 1000; // æ°ç©åID
        owner.buyGoods(newGoodsId);
        
        // ç§»é¤åæç©å
        owner.getGoods().remove(config.getId());
    }
    
    /**
     * åæ¶åæ
     */
    public boolean cancelCompose() {
        if (!isComposing) {
            return false;
        }
        
        isComposing = false;
        state = GoodsState.FREE;
        
        // åéç©åååæ¶æ?
        owner.sendGoodsChangeToClient(GoodsOp.OVERLAP_CHANGE, this);
        
        return true;
    }
    
    /**
     * åºå®ç©å
     */
    public int sell() {
        // è·ååºå®ä»·æ ¼
        int sellPrice = config.getSellPrice() * count;
        
        // å¢å éå¸
        owner.setGold(owner.getGold() + sellPrice);
        
        // ç§»é¤ç©å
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
 * ç©åç¶ææä¸?
 */
enum GoodsState {
    FREE(0, "ç©ºé²"),
    COOLDOWN(1, "å·å´ä¸?),
    COMPOSING(2, "åæä¸?),
    LOCKED(3, "éå®");
    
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
        return FREE; // é»è®¤ç©ºé²
    }
}

