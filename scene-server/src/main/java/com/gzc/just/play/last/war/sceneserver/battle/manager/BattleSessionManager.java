package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 战斗会话管理器
 * 管理所有战斗的生命周期
 * 对应C++的SSBattleMgr
 */
@Slf4j
@Component
public class BattleSessionManager {
    
    /** 战斗ID生成器 */
    private static final AtomicLong battleIdGenerator = new AtomicLong(1000);
    
    /** 所有战斗映射 */
    private final ConcurrentHashMap<Long, BattleInfo> allBattles = new ConcurrentHashMap<>();
    
    /** 用户ID到战斗ID的映射 */
    private final ConcurrentHashMap<Long, Long> userToBattle = new ConcurrentHashMap<>();
    
    /** 等待中的战斗队列 */
    private final Queue<BattleInfo> waitingBattles = new LinkedList<>();
    
    // ==================== 心跳相关 ====================
    /** 最后一次心跳时间 */
    private long lastHeartbeatTime = System.currentTimeMillis();
    
    /**
     * 创建新的战斗会话
     */
    public BattleInfo createBattle(BattleInfo.BattleType battleType, 
                                    Integer mapId, 
                                    Integer maxPlayers) {
        BattleInfo battle = new BattleInfo();
        battle.setBattleId(battleIdGenerator.incrementAndGet());
        battle.setStatus(BattleInfo.BattleStatus.WAITING);
        battle.setBattleType(battleType);
        battle.setMapId(mapId);
        battle.setMaxPlayers(maxPlayers);
        battle.setStartTime(System.currentTimeMillis());
        battle.setHeartBeatTime(System.currentTimeMillis());
        
        allBattles.put(battle.getBattleId(), battle);
        log.info("创建新战斗: battleId={}, type={}, mapId={}", 
                battle.getBattleId(), battleType, mapId);
        
        return battle;
    }
    
    /**
     * 获取战斗
     */
    public BattleInfo getBattle(Long battleId) {
        return allBattles.get(battleId);
    }
    
    /**
     * 添加玩家到战斗
     */
    public boolean addPlayerToBattle(Long battleId, BattleUserInfo userInfo) {
        BattleInfo battle = getBattle(battleId);
        if (battle == null) {
            log.warn("战斗不存在: battleId={}", battleId);
            return false;
        }
        
        if (battle.isFull()) {
            log.warn("战斗已满: battleId={}", battleId);
            return false;
        }
        
        battle.addBattleUser(userInfo);
        userToBattle.put(userInfo.getUserId(), battleId);
        
        log.info("玩家加入战斗: userId={}, battleId={}, 战斗人数={}", 
                userInfo.getUserId(), battleId, battle.getPlayerCount());
        
        return true;
    }
    
    /**
     * 移除玩家出战斗
     */
    public void removePlayerFromBattle(Long userId) {
        Long battleId = userToBattle.remove(userId);
        if (battleId == null) {
            return;
        }
        
        BattleInfo battle = getBattle(battleId);
        if (battle != null) {
            battle.getBattleUsers().removeIf(u -> u.getUserId().equals(userId));
            
            // 检查是否需要结束战斗
            if (battle.getBattleUsers().isEmpty()) {
                endBattle(battleId);
            }
            
            log.info("玩家离开战斗: userId={}, battleId={}, 战斗人数={}", 
                    userId, battleId, battle.getPlayerCount());
        }
    }
    
    /**
     * 获取用户所在的战斗
     */
    public BattleInfo getUserBattle(Long userId) {
        Long battleId = userToBattle.get(userId);
        return battleId != null ? getBattle(battleId) : null;
    }
    
    /**
     * 开始战斗
     */
    public boolean startBattle(Long battleId) {
        BattleInfo battle = getBattle(battleId);
        if (battle == null) {
            return false;
        }
        
        if (battle.getStatus() != BattleInfo.BattleStatus.WAITING) {
            log.warn("战斗状态不对: battleId={}, status={}", 
                    battleId, battle.getStatus());
            return false;
        }
        
        battle.setStatus(BattleInfo.BattleStatus.IN_PROGRESS);
        battle.setStartTime(System.currentTimeMillis());
        
        log.info("战斗开始: battleId={}, 玩家数={}", battleId, battle.getPlayerCount());
        
        return true;
    }
    
    /**
     * 结束战斗
     */
    public void endBattle(Long battleId) {
        BattleInfo battle = getBattle(battleId);
        if (battle == null) {
            return;
        }
        
        battle.setStatus(BattleInfo.BattleStatus.FINISHED);
        battle.setEndTime(System.currentTimeMillis());
        battle.setDuration(battle.getEndTime() - battle.getStartTime());
        
        // 移除所有玩家
        List<Long> playerIds = new ArrayList<>();
        for (BattleUserInfo user : battle.getBattleUsers()) {
            playerIds.add(user.getUserId());
        }
        playerIds.forEach(this::removePlayerFromBattle);
        
        // 移除战斗
        allBattles.remove(battleId);
        
        log.info("战斗结束: battleId={}, 持续时间={}ms", battleId, battle.getDuration());
    }
    
    /**
     * 获取活跃战斗数量
     */
    public int getActiveBattleCount() {
        return (int) allBattles.values().stream()
                .filter(b -> b.getStatus() == BattleInfo.BattleStatus.IN_PROGRESS)
                .count();
    }
    
    /**
     * 获取所有战斗数量
     */
    public int getTotalBattleCount() {
        return allBattles.size();
    }
    
    /**
     * 处理心跳
     */
    public void onHeartbeat() {
        long currentTime = System.currentTimeMillis();
        this.lastHeartbeatTime = currentTime;
        
        // 更新每个战斗的心跳时间
        for (BattleInfo battle : allBattles.values()) {
            battle.setHeartBeatTime(currentTime);
        }
        
        // 检查超时战斗
        checkTimeoutBattles();
    }
    
    /**
     * 检查超时战斗
     */
    private void checkTimeoutBattles() {
        long currentTime = System.currentTimeMillis();
        long timeoutThreshold = 5 * 60 * 1000; // 5分钟
        
        List<Long> timeoutBattles = new ArrayList<>();
        
        for (BattleInfo battle : allBattles.values()) {
            if (battle.getStatus() == BattleInfo.BattleStatus.WAITING) {
                if (currentTime - battle.getStartTime() > timeoutThreshold) {
                    timeoutBattles.add(battle.getBattleId());
                }
            }
        }
        
        for (Long battleId : timeoutBattles) {
            log.warn("战斗超时，自动结束: battleId={}", battleId);
            endBattle(battleId);
        }
    }
    
    /**
     * 获取所有活跃战斗列表
     */
    public List<BattleInfo> getActiveBattles() {
        return new ArrayList<>(allBattles.values());
    }
    
    /**
     * 获取玩家在战斗中的信息
     */
    public BattleUserInfo getPlayerBattleInfo(Long userId) {
        BattleInfo battle = getUserBattle(userId);
        if (battle == null) {
            return null;
        }
        
        for (BattleUserInfo user : battle.getBattleUsers()) {
            if (user.getUserId().equals(userId)) {
                return user;
            }
        }
        
        return null;
    }
    
    /**
     * 更新玩家战斗信息
     */
    public void updatePlayerBattleInfo(Long userId, BattleUserInfo userInfo) {
        BattleInfo battle = getUserBattle(userId);
        if (battle != null) {
            for (int i = 0; i < battle.getBattleUsers().size(); i++) {
                if (battle.getBattleUsers().get(i).getUserId().equals(userId)) {
                    battle.getBattleUsers().set(i, userInfo);
                    break;
                }
            }
        }
    }
    
    /**
     * 清空所有战斗数据（仅用于测试或关闭）
     */
    public void clearAllBattles() {
        allBattles.clear();
        userToBattle.clear();
        log.info("已清空所有战斗数据");
    }
}
