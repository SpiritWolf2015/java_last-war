package com.gzc.just.play.last.war.sceneserver.battle.service;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleRecord;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 战斗业务服务层
 * 处理战斗相关的业务逻辑
 */
@Slf4j
@Service
public class BattleService {
    
    @Autowired
    private BattleSessionManager battleSessionManager;
    
    /**
     * 创建新的战斗
     */
    public BattleInfo createBattle(BattleInfo.BattleType battleType,
                                   Integer mapId,
                                   Integer maxPlayers,
                                   List<Long> team1Players,
                                   List<Long> team2Players) {
        BattleInfo battle = battleSessionManager.createBattle(battleType, mapId, maxPlayers);
        
        battle.setTeam1Players(team1Players != null ? team1Players : new ArrayList<>());
        battle.setTeam2Players(team2Players != null ? team2Players : new ArrayList<>());
        
        log.info("创建战斗: battleId={}, type={}", battle.getBattleId(), battleType);
        
        return battle;
    }
    
    /**
     * 玩家加入战斗
     */
    public boolean joinBattle(Long battleId, Long userId, String nickname, Long characterId) {
        BattleInfo battle = battleSessionManager.getBattle(battleId);
        if (battle == null) {
            log.warn("战斗不存在: battleId={}", battleId);
            return false;
        }
        
        // 创建玩家战斗信息
        BattleUserInfo userInfo = new BattleUserInfo();
        userInfo.setUserId(userId);
        userInfo.setNickname(nickname);
        userInfo.setCharacterId(characterId);
        userInfo.setHeroChoosed(false);
        userInfo.setLoadComplete(false);
        userInfo.setKillCount(0);
        userInfo.setDeathCount(0);
        userInfo.setGoldGain(0);
        userInfo.setExpGain(0);
        
        // 分配队伍
        if (battle.getTeam1Players().size() <= battle.getTeam2Players().size()) {
            userInfo.setTeamId(1);
            battle.getTeam1Players().add(userId);
        } else {
            userInfo.setTeamId(2);
            battle.getTeam2Players().add(userId);
        }
        
        return battleSessionManager.addPlayerToBattle(battleId, userInfo);
    }
    
    /**
     * 玩家离开战斗
     */
    public void leaveBattle(Long userId) {
        BattleInfo battle = battleSessionManager.getUserBattle(userId);
        if (battle != null) {
            battleSessionManager.removePlayerFromBattle(userId);
            
            // 如果战斗还在进行中，记录玩家离线
            if (battle.getStatus() == BattleInfo.BattleStatus.IN_PROGRESS) {
                BattleUserInfo userInfo = battleSessionManager.getPlayerBattleInfo(userId);
                if (userInfo != null) {
                    userInfo.setOffline(true);
                    userInfo.setOfflineTime(System.currentTimeMillis());
                }
            }
        }
    }
    
    /**
     * 开始战斗
     */
    public boolean startBattle(Long battleId) {
        BattleInfo battle = battleSessionManager.getBattle(battleId);
        if (battle == null) {
            log.warn("战斗不存在: battleId={}", battleId);
            return false;
        }
        
        if (battle.getPlayerCount() < 2) {
            log.warn("玩家数不足，无法开始战斗: battleId={}, players={}", 
                    battleId, battle.getPlayerCount());
            return false;
        }
        
        return battleSessionManager.startBattle(battleId);
    }
    
    /**
     * 结束战斗
     */
    public BattleRecord endBattle(Long battleId, Integer winnerTeamId) {
        BattleInfo battle = battleSessionManager.getBattle(battleId);
        if (battle == null) {
            log.warn("战斗不存在: battleId={}", battleId);
            return null;
        }
        
        // 创建战斗记录
        BattleRecord record = new BattleRecord();
        record.setBattleId(battleId);
        record.setStartTime(battle.getStartTime());
        record.setEndTime(System.currentTimeMillis());
        record.setDuration((record.getEndTime() - record.getStartTime()) / 1000);
        record.setMapId(battle.getMapId());
        record.setBattleType(battle.getBattleType().name());
        record.setWinnerTeamId(winnerTeamId);
        
        // 记录获胜者和失败者
        if (winnerTeamId == 1) {
            record.setWinnerPlayerIds(new ArrayList<>(battle.getTeam1Players()));
            record.setLoserPlayerIds(new ArrayList<>(battle.getTeam2Players()));
            record.setLoserTeamId(2);
        } else {
            record.setWinnerPlayerIds(new ArrayList<>(battle.getTeam2Players()));
            record.setLoserPlayerIds(new ArrayList<>(battle.getTeam1Players()));
            record.setLoserTeamId(1);
        }
        
        // 统计数据
        aggregateBattleStatistics(battle, record);
        
        battle.setBattleRecord(record);
        battleSessionManager.endBattle(battleId);
        
        log.info("战斗结束: battleId={}, 获胜队伍={}", battleId, winnerTeamId);
        
        return record;
    }
    
    /**
     * 统计战斗数据
     */
    private void aggregateBattleStatistics(BattleInfo battle, BattleRecord record) {
        int totalKills = 0;
        int totalDeaths = 0;
        long totalDamage = 0;
        long totalHealing = 0;
        
        for (BattleUserInfo user : battle.getBattleUsers()) {
            totalKills += user.getKillCount() != null ? user.getKillCount() : 0;
            totalDeaths += user.getDeathCount() != null ? user.getDeathCount() : 0;
        }
        
        record.setTotalKills(totalKills);
        record.setTotalDeaths(totalDeaths);
        record.setTotalDamage(totalDamage);
        record.setTotalHealing(totalHealing);
    }
    
    /**
     * 记录玩家杀敌
     */
    public void recordPlayerKill(Long userId, Long targetId) {
        BattleUserInfo userInfo = battleSessionManager.getPlayerBattleInfo(userId);
        if (userInfo != null) {
            userInfo.addKill();
            log.debug("玩家杀敌: userId={}, targetId={}, 杀敌数={}", 
                    userId, targetId, userInfo.getKillCount());
        }
    }
    
    /**
     * 记录玩家死亡
     */
    public void recordPlayerDeath(Long userId) {
        BattleUserInfo userInfo = battleSessionManager.getPlayerBattleInfo(userId);
        if (userInfo != null) {
            userInfo.addDeath();
            log.debug("玩家死亡: userId={}, 死亡次数={}", userId, userInfo.getDeathCount());
        }
    }
    
    /**
     * 玩家受伤
     */
    public void playerTakeDamage(Long userId, int damage) {
        BattleUserInfo userInfo = battleSessionManager.getPlayerBattleInfo(userId);
        if (userInfo != null) {
            userInfo.takeDamage(damage);
            
            if (userInfo.getCurrentHealth() <= 0) {
                recordPlayerDeath(userId);
            }
        }
    }
    
    /**
     * 玩家恢复生命值
     */
    public void playerRecoverHealth(Long userId, int amount) {
        BattleUserInfo userInfo = battleSessionManager.getPlayerBattleInfo(userId);
        if (userInfo != null) {
            userInfo.recoverHealth(amount);
        }
    }
    
    /**
     * 获取战斗信息
     */
    public BattleInfo getBattleInfo(Long battleId) {
        return battleSessionManager.getBattle(battleId);
    }
    
    /**
     * 获取用户所在的战斗
     */
    public BattleInfo getUserBattle(Long userId) {
        return battleSessionManager.getUserBattle(userId);
    }
    
    /**
     * 获取玩家战斗统计信息
     */
    public BattleUserInfo getPlayerBattleStats(Long userId) {
        return battleSessionManager.getPlayerBattleInfo(userId);
    }
    
    /**
     * 获取活跃战斗列表
     */
    public List<BattleInfo> getActiveBattles() {
        return battleSessionManager.getActiveBattles();
    }
    
    /**
     * 处理战斗心跳
     */
    public void processBattleHeartbeat() {
        battleSessionManager.onHeartbeat();
    }
    
    /**
     * 获取活跃战斗数量
     */
    public int getActiveBattleCount() {
        return battleSessionManager.getActiveBattleCount();
    }
    
    /**
     * 同步所有战斗信息到中央服务器
     */
    public void syncAllBattleInfo() {
        List<BattleInfo> battles = getActiveBattles();
        log.info("同步战斗信息到中央服务器: 活跃战斗数={}", battles.size());
        
        for (BattleInfo battle : battles) {
            // TODO: 发送消息到中央服务器
            log.debug("同步战斗: battleId={}, 玩家数={}", 
                    battle.getBattleId(), battle.getPlayerCount());
        }
    }
}
