package com.gzc.just.play.last.war.centralserver.battle;

import com.gzc.just.play.last.war.centralserver.config.CentralServerConfig;
import com.gzc.just.play.last.war.centralserver.service.UserStatusService;
import com.gzc.just.play.last.war.centralserver.battle.model.Battle;
import com.gzc.just.play.last.war.centralserver.battle.model.BattleRoom;
import com.gzc.just.play.last.war.centralserver.battle.model.BattleStatus;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.common.thread.VirtualExecutors;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;


@Component("central-battleManager")
public class BattleManager {
    private static final Logger logger = LoggerFactory.getLogger(BattleManager.class);
    
    @Autowired(required = false)
    private CentralServerConfig config;
    
    @Autowired(required = false)
    private UserStatusService userService;
    
    @Autowired(required = false)
    private BattleSettlementService battleSettlementService;

    
    private final ConcurrentHashMap<Long, Battle> battleMap = new ConcurrentHashMap<>();
    
    private final ConcurrentHashMap<Long, BattleRoom> battleRoomMap = new ConcurrentHashMap<>();
    
    private final ConcurrentHashMap<Long, Long> userToBattleId = new ConcurrentHashMap<>();
    
    private final ConcurrentHashMap<Long, Long> userToRoomId = new ConcurrentHashMap<>();
    
    /** battleId 由全局唯一发号器分配（对齐 C++ CCSBattleMgr::GenerateBattleID()），本类不再自带计数器 */
    @Autowired(required = false)
    private BattleIdGenerator battleIdGenerator;

    private final AtomicLong roomIdGenerator = new AtomicLong(1000);

    private ScheduledExecutorService scheduler;
    private ScheduledFuture<?> cleanupTask;

    @PostConstruct
    public void init() {
        scheduler = VirtualExecutors.newVirtualScheduledExecutor("central-battle-manager");
        cleanupTask = scheduler.scheduleWithFixedDelay(this::cleanupExpiredBattles, 0, 60_000, TimeUnit.MILLISECONDS);

        logger.info("BattleManager initialized");
    }

    
    @PreDestroy
    public void destroy() {
        if (cleanupTask != null) {
            cleanupTask.cancel(false);
            cleanupTask = null;
        }
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }

        for (Battle battle : battleMap.values()) {
            destroyBattle(battle.getBattleId());
        }

        for (BattleRoom room : battleRoomMap.values()) {
            destroyRoom(room.getRoomId());
        }

        logger.info("BattleManager destroyed");
    }

    
    public CompletableFuture<Battle> createBattle(long creatorId, String battleName, int mapId, int maxPlayers) {
        long battleId = battleIdGenerator.next();
        
        logger.info("Creating battle: creatorId={}, battleName={}, mapId={}, maxPlayers={}, battleId={}", 
                   creatorId, battleName, mapId, maxPlayers, battleId);
        
        Battle battle = new Battle();
        battle.setBattleId(battleId);
        battle.setCreatorId(creatorId);
        battle.setBattleName(battleName);
        battle.setMapId(mapId);
        battle.setMaxPlayers(maxPlayers);
        battle.setStatus(BattleStatus.WAITING);
        battle.setCreateTime(System.currentTimeMillis());
        
        battle.addPlayer(creatorId);
        
        battleMap.put(battleId, battle);
        userToBattleId.put(creatorId, battleId);
        
        notifySceneServerCreateBattle(battle);
        
        return CompletableFuture.completedFuture(battle);
    }
    
    public Battle getBattle(long battleId) {
        return battleMap.get(battleId);
    }

    /**
     * 记录已经下发到 Scene 的 battle 快照，保留玩家归属与分组，供 FinishBattle 结算使用。
     */
    public Battle registerSceneBattle(long battleId,
                                      String battleName,
                                      int mapId,
                                      int maxPlayers,
                                      Map<Long, Integer> playerGroupIds) {
        Battle battle = new Battle();
        battle.setBattleId(battleId);
        battle.setBattleName(battleName);
        battle.setMapId(mapId);
        battle.setMaxPlayers(Math.max(1, maxPlayers));
        battle.setStatus(BattleStatus.STARTED);
        long now = System.currentTimeMillis();
        battle.setCreateTime(now);
        battle.setStartTime(now);

        if (playerGroupIds != null) {
            for (Map.Entry<Long, Integer> entry : playerGroupIds.entrySet()) {
                if (entry == null || entry.getKey() == null || entry.getKey() <= 0) {
                    continue;
                }
                int groupId = entry.getValue() != null ? entry.getValue() : 0;
                battle.addPlayer(entry.getKey(), groupId);
                userToBattleId.put(entry.getKey(), battleId);
            }
        }

        battleMap.put(battleId, battle);
        logger.info("Registered scene battle snapshot: battleId={}, players={}, mapId={}",
                battleId,
                battle.getPlayerCount(),
                mapId);
        return battle;
    }

    
    public boolean addPlayerToBattle(long battleId, long playerId) {
        Battle battle = battleMap.get(battleId);
        if (battle == null) {
            logger.warn("Battle {} not found", battleId);
            return false;
        }
        
        if (battle.getPlayerCount() >= battle.getMaxPlayers()) {
            logger.warn("Battle {} is full", battleId);
            return false;
        }
        
        battle.addPlayer(playerId);
        userToBattleId.put(playerId, battleId);
        
        logger.debug("Player {} joined battle {}", playerId, battleId);
        notifySceneServerPlayerJoined(battleId, playerId);
        
        return true;
    }
    
    public boolean removePlayerFromBattle(long battleId, long playerId) {
        Battle battle = battleMap.get(battleId);
        if (battle == null) {
            logger.warn("Battle {} not found", battleId);
            return false;
        }
        
        battle.removePlayer(playerId);
        userToBattleId.remove(playerId);
        
        logger.debug("Player {} left battle {}", playerId, battleId);
        notifySceneServerPlayerLeft(battleId, playerId);
        
        if (battle.getPlayerCount() == 0) {
            destroyBattle(battleId);
        }
        
        return true;
    }
    
    public boolean startBattle(long battleId) {
        Battle battle = battleMap.get(battleId);
        if (battle == null) {
            logger.warn("Battle {} not found", battleId);
            return false;
        }
        
        if (battle.getStatus() != BattleStatus.WAITING) {
            logger.warn("Battle {} status is {}, cannot start", battleId, battle.getStatus());
            return false;
        }
        
        battle.setStatus(BattleStatus.STARTED);
        logger.info("Battle {} started", battleId);
        notifySceneServerStartBattle(battleId);
        
        return true;
    }
    
    public boolean finishBattle(long battleId) {
        Battle battle = battleMap.get(battleId);
        if (battle == null) {
            logger.warn("Battle {} not found", battleId);
            return false;
        }
        
        if (battle.getStatus() == BattleStatus.FINISHED) {
            logger.debug("Battle {} already finished", battleId);
            return false;
        }
        
        battle.setStatus(BattleStatus.FINISHED);
        battle.setFinishTime(System.currentTimeMillis());
        logger.info("Battle {} finished", battleId);
        notifySceneServerFinishBattle(battleId);
        
        return true;
    }

    /**
     * 对齐 C++ `CCSBattleMgr::OnMsgFromSS_FinishedBattle(...)`：消费 Scene 上报的战斗结果并清理 battle 归属。
     */
    public boolean completeBattleFromSceneResult(SSToCS.FinishBattle finishBattle) {
        if (finishBattle == null || !finishBattle.hasBattleid()) {
            logger.warn("[BATTLE_FINISH] FinishBattle message missing battleId");
            return false;
        }

        long battleId = finishBattle.getBattleid();
        Battle battle = battleMap.get(battleId);
        if (battle == null) {
            logger.warn("[BATTLE_FINISH] Battle {} not found when accepting Scene result", battleId);
            return false;
        }

        battle.setStatus(BattleStatus.FINISHED);
        battle.setFinishTime(System.currentTimeMillis());

        int settledUsers = 0;
        try {
            if (battleSettlementService != null) {
                settledUsers = battleSettlementService.settleBattle(battle, finishBattle);
            }
        } catch (Exception e) {
            logger.error("[BATTLE_FINISH] Battle settlement failed after accepting Scene result: battleId={}", battleId, e);
        }

        battleMap.remove(battleId);
        for (Long playerId : battle.getPlayers()) {
            userToBattleId.remove(playerId);
        }

        logger.info("[BATTLE_FINISH] Scene result accepted: battleId={}, winGrpId={}, userResults={}, settledUsers={}, duration={}ms",
                battleId,
                finishBattle.hasWinGrpID() ? finishBattle.getWinGrpID() : 0,
                finishBattle.getBattelUserDataListCount(),
                settledUsers,
                battle.getDuration());
        return true;
    }


    
    /**
     * 当前持有的全部 battleId（供 SS 对账取差集使用）。
     *
     * @return battleId 快照
     */
    public Set<Long> getBattleIds() {
        return Collections.unmodifiableSet(new HashSet<>(battleMap.keySet()));
    }

    /**
     * 清除对账差集里的孤儿战斗：只从本进程战斗表移除并解除玩家归属，
     * SHALL NOT 触发结算、SHALL NOT 通知 SceneServer。
     *
     * <p>对齐 C++ {@code CCSBattleMgr::OnMsgFromSS_AllBattleInfo} 里的
     * {@code OnFinish(NULL)} + erase + delete（{@code CSBattleMgr_SSMsg.cpp:35-40}）：
     * 该动作是清理而非结算，SS 上已没有这场战斗。</p>
     *
     * @param battleId 待清除的战斗
     * @return 是否真的清除了一场战斗
     */
    public boolean removeOrphanBattle(long battleId) {
        Battle battle = battleMap.remove(battleId);
        if (battle == null) {
            return false;
        }
        for (Long playerId : battle.getPlayers()) {
            userToBattleId.remove(playerId);
        }
        logger.warn("Orphan battle {} removed by SS reconciliation", battleId);
        return true;
    }

    public void destroyBattle(long battleId) {
        Battle battle = battleMap.remove(battleId);
        if (battle != null) {
            for (Long playerId : battle.getPlayers()) {
                userToBattleId.remove(playerId);
            }
            logger.info("Battle {} destroyed", battleId);
            notifySceneServerDestroyBattle(battleId);
        }
    }
    
    public BattleRoom createRoom(long creatorId, String roomName) {
        long roomId = roomIdGenerator.incrementAndGet();
        
        BattleRoom room = new BattleRoom();
        room.setRoomId(roomId);
        room.setCreatorId(creatorId);
        room.setRoomName(roomName);
        room.setCreateTime(System.currentTimeMillis());
        
        battleRoomMap.put(roomId, room);
        userToRoomId.put(creatorId, roomId);
        
        logger.info("Room {} created by player {}", roomId, creatorId);
        return room;
    }
    
    public BattleRoom createBattleRoom(List<Long> playerIds, String roomName, int mapId) {
        long roomId = roomIdGenerator.incrementAndGet();
        
        BattleRoom room = new BattleRoom();
        room.setRoomId(roomId);
        if (!playerIds.isEmpty()) {
            room.setCreatorId(playerIds.get(0));
        }
        room.setRoomName(roomName);
        room.setCreateTime(System.currentTimeMillis());
        room.setMaxPlayers(playerIds.size());
        room.setCurrentPlayers(playerIds.size());
        
        battleRoomMap.put(roomId, room);
        for (Long playerId : playerIds) {
            userToRoomId.put(playerId, roomId);
        }
        
        logger.info("BattleRoom {} created with {} players, mapId: {}", roomId, playerIds.size(), mapId);
        return room;
    }
    
    public BattleRoom getRoom(long roomId) {
        return battleRoomMap.get(roomId);
    }
    
    public void destroyRoom(long roomId) {
        BattleRoom room = battleRoomMap.remove(roomId);
        if (room != null) {
            userToRoomId.remove(room.getCreatorId());
            logger.info("Room {} destroyed", roomId);
        }
    }
    
    public int getBattleCount() {
        return battleMap.size();
    }
    
    public int getActivePlayerCount() {
        int count = 0;
        for (Battle battle : battleMap.values()) {
            count += battle.getPlayerCount();
        }
        return count;
    }
    
    public void cleanupExpiredBattles() {

        long currentTime = System.currentTimeMillis();
        long timeout = 600000;
        List<Long> expiredBattles = new ArrayList<>();
        
        for (Battle battle : battleMap.values()) {
            long battleAge = currentTime - battle.getCreateTime();
            if (battleAge > timeout && battle.getStatus() == BattleStatus.WAITING) {
                expiredBattles.add(battle.getBattleId());
            }
        }
        
        for (Long battleId : expiredBattles) {
            logger.info("Cleaning up expired battle {}", battleId);
            destroyBattle(battleId);
        }
    }
    
    private void notifySceneServerCreateBattle(Battle battle) {
        logger.debug("Notifying SceneServer to create battle {}", battle.getBattleId());
    }
    
    private void notifySceneServerPlayerJoined(long battleId, long userId) {
        logger.debug("Notifying SceneServer player {} joined battle {}", userId, battleId);
    }
    
    private void notifySceneServerPlayerLeft(long battleId, long userId) {
        logger.debug("Notifying SceneServer player {} left battle {}", userId, battleId);
    }
    
    private void notifySceneServerStartBattle(long battleId) {
        logger.debug("Notifying SceneServer battle {} started", battleId);
    }
    
    private void notifySceneServerFinishBattle(long battleId) {
        logger.debug("Notifying SceneServer battle {} finished", battleId);
    }
    
    private void notifySceneServerDestroyBattle(long battleId) {
        logger.debug("Notifying SceneServer battle {} destroyed", battleId);
    }
    
    public enum BattleResult {
        WIN,
        LOSE,
        DRAW,
        TIMEOUT
    }
}
