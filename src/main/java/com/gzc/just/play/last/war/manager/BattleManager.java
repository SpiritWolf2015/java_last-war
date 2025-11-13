package com.gzc.just.play.last.war.manager;

import com.gzc.just.play.last.war.manager.Battle;
import com.gzc.just.play.last.war.constants.BattleType;
import com.gzc.just.play.last.war.model.User;
import com.gzc.just.play.last.war.message.MessageDispatcher;
import com.gzc.just.play.last.war.message.BattleMessageHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/**
 * ææç®¡çå?
 * å¯¹åºC++ä¸­çCSSBattleMgr
 */
@Service
public class BattleManager {
    private static final Logger logger = LoggerFactory.getLogger(BattleManager.class);
    
    private final Map<Long, Battle> battleMap = new ConcurrentHashMap<>();
    private final Map<Long, User> userGuidMap = new ConcurrentHashMap<>();
    private final Map<String, User> userNetInfoMap = new ConcurrentHashMap<>();
    private final BattleMessageHandler messageHandler;
    private final MessageDispatcher messageDispatcher;
    private final ExecutorService battleExecutor;
    
    private final AtomicLong maxBattleId = new AtomicLong(0);
    
    @Autowired
    public BattleManager(BattleMessageHandler messageHandler, MessageDispatcher messageDispatcher) {
        this.messageHandler = messageHandler;
        this.messageDispatcher = messageDispatcher;
        // ä½¿ç¨èæçº¿ç¨æ§è¡å?
        this.battleExecutor = Executors.newVirtualThreadPerTaskExecutor();
    }
    
    /**
     * åå»ºæ°ææ?- æ¯ä¸ªææè¿è¡å¨ç¬ç«èæçº¿ç¨ä¸­
     */
    public CompletableFuture<Battle> createBattle(BattleType type, int mapId) {
        return CompletableFuture.supplyAsync(() -> {
            long battleId = generateBattleId();
            Battle battle = new Battle(this, type, battleId, mapId);
            
            battleMap.put(battleId, battle);
            
            // å¨èæçº¿ç¨ä¸­å¯å¨ææ
            Thread.startVirtualThread(() -> {
                try {
                    battle.start();
                } catch (Exception e) {
                    logger.error("Battle start error: battleId={}", battleId, e);
                    removeBattle(battleId);
                }
            });
            
            logger.info("Created battle: id={}, type={}, mapId={}", battleId, type, mapId);
            return battle;
        }, battleExecutor);
    }
    
    /**
     * è·åææ
     */
    public Battle getBattle(long battleId) {
        return battleMap.get(battleId);
    }
    
    /**
     * ç§»é¤ææ
     */
    public void removeBattle(long battleId) {
        Battle battle = battleMap.remove(battleId);
        if (battle != null) {
            battle.stop();
            logger.info("Removed battle: id={}", battleId);
        }
    }
    
    /**
     * è·åæææ»æ°
     */
    public int getBattleCount() {
        return battleMap.size();
    }
    
    /**
     * çæææID
     */
    public long generateBattleId() {
        return maxBattleId.incrementAndGet();
    }
    
    private final AtomicLong maxObjectId = new AtomicLong(0);
    
    /**
     * çæå¯¹è±¡ID
     */
    public long generateObjectId() {
        return maxObjectId.incrementAndGet();
    }
    
    /**
     * æ·»å ç¨æ·
     */
    public void addUser(User user) {
        userGuidMap.put(user.getGuid(), user);
    }
    
    /**
     * ç§»é¤ç¨æ·
     */
    public void removeUser(long userGuid) {
        User user = userGuidMap.remove(userGuid);
        if (user != null) {
            userNetInfoMap.remove(user.getGuid() + "_" + user.getNetSessionId());
        }
    }
    
    /**
     * æ ¹æ®GUIDè·åç¨æ·
     */
    public User getUserByGuid(long userGuid) {
        return userGuidMap.get(userGuid);
    }
    
    /**
     * å¿è·³æ´æ°
     */
    public void onHeartBeat(long currentTime, long deltaTime) {
        // æ´æ°ææææ?
        battleMap.values().forEach(battle -> {
            try {
                battle.update(currentTime, deltaTime);
            } catch (Exception e) {
                logger.error("Battle update error: battleId={}", battle.getId(), e);
            }
        });
    }
    
    // Getters
    public Map<Long, Battle> getBattleMap() {
        return battleMap;
    }
    
    public BattleMessageHandler getMessageHandler() {
        return messageHandler;
    }
    
    public MessageDispatcher getMessageDispatcher() {
        return messageDispatcher;
    }
}
