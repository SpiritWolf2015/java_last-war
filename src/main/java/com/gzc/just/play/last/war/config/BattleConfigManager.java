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
 * ææéç½®ç®¡çå?
 */
@Component
public class BattleConfigManager {
    private static final Logger logger = LoggerFactory.getLogger(BattleConfigManager.class);
    
    // éç½®ç¼å­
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
     * å è½½éç½®
     */
    private void loadConfigs() {
        // è¿éåºè¯¥ä»éç½®æä»¶ææ°æ®åºå è½½éç½?
        // ä¸ºäºç®åï¼æä»¬åå»ºä¸äºé»è®¤éç½?
        
        loadBuffConfigs();
        loadSkillConfigs();
        loadSkillEffectConfigs();
        loadGoodsConfigs();
        loadHeroConfigs();
        loadMapConfigs();
        
        logger.info("Loaded all battle configurations");
    }
    
    /**
     * å è½½Bufféç½®
     */
    private void loadBuffConfigs() {
        // ç¤ºä¾Bufféç½®
        BuffConfig stunBuff = new BuffConfig(1001, "ç©æ", 2000, false, false);
        buffConfigMap.put(1001, stunBuff);
        
        BuffConfig speedBuff = new BuffConfig(1002, "å é?, 5000, true, false);
        buffConfigMap.put(1002, speedBuff);
        
        // æ´å¤Bufféç½®...
    }
    
    /**
     * å è½½æè½éç½?
     */
    private void loadSkillConfigs() {
        // ç¤ºä¾æè½éç½?
        SkillConfig basicAttack = new SkillConfig(1, "æ®éæ»å?, 0, 0, 0, 0, 600, 0, false);
        skillConfigMap.put(1, basicAttack);
        
        SkillConfig fireball = new SkillConfig(1001, "ç«çæ?, 1000, 500, 2000, 50, 800, 6000, true);
        skillConfigMap.put(1001, fireball);
        
        // æ´å¤æè½éç½?..
    }
    
    /**
     * å è½½æè½ææéç½?
     */
    private void loadSkillEffectConfigs() {
        // ç¤ºä¾æè½ææéç½?
        SkillEffectConfig damageEffect = new SkillEffectConfig(1, "ç´æ¥ä¼¤å®³", 0, true);
        skillEffectConfigMap.put(1, damageEffect);
        
        SkillEffectConfig stunEffect = new SkillEffectConfig(2, "ç©æ", 2000, false);
        skillEffectConfigMap.put(2, stunEffect);
        
        // æ´å¤æè½ææéç½?..
    }
    
    /**
     * å è½½ç©åéç½®
     */
    private void loadGoodsConfigs() {
        // ç¤ºä¾ç©åéç½®
        GoodsConfig healthPotion = new GoodsConfig(1001, "çå½è¯æ°´", 50, 0, 100);
        goodsConfigMap.put(1001, healthPotion);
        
        GoodsConfig manaPotion = new GoodsConfig(1002, "é­æ³è¯æ°´", 50, 0, 100);
        goodsConfigMap.put(1002, manaPotion);
        
        // æ´å¤ç©åéç½®...
    }
    
    /**
     * å è½½è±ééç½®
     */
    private void loadHeroConfigs() {
        // ç¤ºä¾è±ééç½®
        HeroConfig warrior = new HeroConfig(1001, "æå£«", 600, 0, 60, 30, 300, 0);
        heroConfigMap.put(1001, warrior);
        
        HeroConfig mage = new HeroConfig(1002, "æ³å¸", 400, 0, 40, 20, 320, 0);
        heroConfigMap.put(1002, mage);
        
        // æ´å¤è±ééç½®...
    }
    
    /**
     * å è½½å°å¾éç½®
     */
    private void loadMapConfigs() {
        // ç¤ºä¾å°å¾éç½®
        MapConfig summonersRift = new MapConfig(1, "å¬å¤å¸å³¡è°?, 10000, 10000, 10, 10);
        mapConfigMap.put(1, summonersRift);
        
        // æ´å¤å°å¾éç½®...
    }
    
    /**
     * è·åBufféç½®
     */
    public static BuffConfig getBuffConfig(int buffId) {
        return buffConfigMap.get(buffId);
    }
    
    /**
     * è·åæè½ææéç½?
     */
    public static SkillEffectConfig getSkillEffectConfig(int effectId) {
        return skillEffectConfigMap.get(effectId);
    }
    
    /**
     * è·åæè½éç½?
     */
    public static SkillConfig getSkillConfig(int skillId) {
        return skillConfigMap.get(skillId);
    }
    
    /**
     * è·åç©åéç½®
     */
    public static GoodsConfig getGoodsConfig(int goodsId) {
        return goodsConfigMap.get(goodsId);
    }
    
    /**
     * è·åè±ééç½®
     */
    public static HeroConfig getHeroConfig(int heroId) {
        return heroConfigMap.get(heroId);
    }
    
    /**
     * è·åå°å¾éç½®
     */
    public static MapConfig getMapConfig(int mapId) {
        return mapConfigMap.get(mapId);
    }
}
