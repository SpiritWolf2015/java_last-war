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
 * 战斗管理器
 * 对应C++中的CSSBattleMgr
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
        // 使用虚拟线程执行器
        this.battleExecutor = Executors.newVirtualThreadPerTaskExecutor();
    }
    
    /**
     * 创建新战斗 - 每个战斗运行在独立虚拟线程中
     */
    public CompletableFuture<Battle> createBattle(BattleType type, int mapId) {
        return CompletableFuture.supplyAsync(() -> {
            long battleId = generateBattleId();
            Battle battle = new Battle(this, type, battleId, mapId);
            
            battleMap.put(battleId, battle);
            
            // 在虚拟线程中启动战斗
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
     * 获取战斗
     */
    public Battle getBattle(long battleId) {
        return battleMap.get(battleId);
    }
    
    /**
     * 移除战斗
     */
    public void removeBattle(long battleId) {
        Battle battle = battleMap.remove(battleId);
        if (battle != null) {
            battle.stop();
            logger.info("Removed battle: id={}", battleId);
        }
    }
    
    /**
     * 获取战斗总数
     */
    public int getBattleCount() {
        return battleMap.size();
    }
    
    /**
     * 生成战斗ID
     */
    public long generateBattleId() {
        return maxBattleId.incrementAndGet();
    }
    
    private final AtomicLong maxObjectId = new AtomicLong(0);
    
    /**
     * 生成对象ID
     */
    public long generateObjectId() {
        return maxObjectId.incrementAndGet();
    }
    
    /**
     * 添加用户
     */
    public void addUser(User user) {
        userGuidMap.put(user.getGuid(), user);
    }
    
    /**
     * 移除用户
     */
    public void removeUser(long userGuid) {
        User user = userGuidMap.remove(userGuid);
        if (user != null) {
            userNetInfoMap.remove(user.getGuid() + "_" + user.getNetSessionId());
        }
    }
    
    /**
     * 根据GUID获取用户
     */
    public User getUserByGuid(long userGuid) {
        return userGuidMap.get(userGuid);
    }
    
    /**
     * 心跳更新
     */
    public void onHeartBeat(long currentTime, long deltaTime) {
        // 更新所有战斗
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