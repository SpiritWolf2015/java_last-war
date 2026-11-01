package com.gzc.just.play.last.war.centralserver.battle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.centralserver.battle.model.Battle;
import com.gzc.just.play.last.war.centralserver.battle.model.BattleRoom;
import com.gzc.just.play.last.war.centralserver.battle.model.BattleStatus;
import com.gzc.just.play.last.war.centralserver.config.CentralServerConfig;
import com.gzc.just.play.last.war.centralserver.service.UserStatusService;
import com.gzc.just.play.last.war.common.thread.VirtualExecutors;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

@Component("central-battleManager")
public class BattleManager {
    private static final Logger LOGGER = LoggerFactory.getLogger(BattleManager.class);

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

    /** SceneServer 实例注册表：战斗销毁时回收该实例的承载计数 */
    @Autowired(required = false)
    private com.gzc.just.play.last.war.centralserver.connection.SceneServerRegistry sceneServerRegistry;

    /** 匹配管理器：孤儿清除时尽力回收玩家在匹配队伍中的归属（缺失时只重置状态） */
    @Autowired(required = false)
    private com.gzc.just.play.last.war.centralserver.match.mgr.MatchMgr matchMgr;

    private final AtomicLong roomIdGenerator = new AtomicLong(1000);

    private ScheduledExecutorService scheduler;

    private ScheduledFuture<?> cleanupTask;

    /** Async 态超时兜底任务（C++ 无此兜底，属刻意补齐） */
    private ScheduledFuture<?> asyncGuardTask;

    /** Async 态超时阈值（毫秒）；配置值非法时回退默认 */
    private static final long DEFAULT_ASYNC_TIMEOUT_MILLIS = 30_000L;

    @org.springframework.beans.factory.annotation.Value("${lastwar.battle.async-timeout-millis:30000}")
    private long asyncTimeoutMillis = DEFAULT_ASYNC_TIMEOUT_MILLIS;

    /** 兜底扫描周期（毫秒） */
    private static final long ASYNC_GUARD_INTERVAL_MILLIS = 5_000L;

    @PostConstruct
    public void init() {
        scheduler = VirtualExecutors.newVirtualScheduledExecutor("central-battle-manager");
        cleanupTask = scheduler.scheduleWithFixedDelay(this::cleanupExpiredBattles, 0, 60_000, TimeUnit.MILLISECONDS);

        LOGGER.info("BattleManager initialized");
    }

    @PreDestroy
    public void destroy() {
        if (cleanupTask != null) {
            cleanupTask.cancel(false);
            cleanupTask = null;
        }
        if (asyncGuardTask != null) {
            asyncGuardTask.cancel(false);
            asyncGuardTask = null;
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

        LOGGER.info("BattleManager destroyed");
    }

    public CompletableFuture<Battle> createBattle(long creatorId, String battleName, int mapId, int maxPlayers) {
        long battleId = battleIdGenerator.next();

        LOGGER.info("Creating battle: creatorId={}, battleName={}, mapId={}, maxPlayers={}, battleId={}",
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
        Map<Long, Integer> playerGroupIds,
        Integer ssId) {
        Battle battle = new Battle();
        battle.setBattleId(battleId);
        battle.setBattleName(battleName);
        battle.setMapId(mapId);
        battle.setMaxPlayers(Math.max(1, maxPlayers));
        battle.setStatus(BattleStatus.STARTED);
        battle.setSsId(ssId);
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
        LOGGER.info("Registered scene battle snapshot: battleId={}, players={}, mapId={}, ssId={}",
            battleId,
            battle.getPlayerCount(),
            mapId,
            ssId);
        return battle;
    }

    public boolean addPlayerToBattle(long battleId, long playerId) {
        Battle battle = battleMap.get(battleId);
        if (battle == null) {
            LOGGER.warn("Battle {} not found", battleId);
            return false;
        }

        if (battle.getPlayerCount() >= battle.getMaxPlayers()) {
            LOGGER.warn("Battle {} is full", battleId);
            return false;
        }

        battle.addPlayer(playerId);
        userToBattleId.put(playerId, battleId);

        LOGGER.debug("Player {} joined battle {}", playerId, battleId);
        notifySceneServerPlayerJoined(battleId, playerId);

        return true;
    }

    public boolean removePlayerFromBattle(long battleId, long playerId) {
        Battle battle = battleMap.get(battleId);
        if (battle == null) {
            LOGGER.warn("Battle {} not found", battleId);
            return false;
        }

        battle.removePlayer(playerId);
        userToBattleId.remove(playerId);

        LOGGER.debug("Player {} left battle {}", playerId, battleId);
        notifySceneServerPlayerLeft(battleId, playerId);

        if (battle.getPlayerCount() == 0) {
            destroyBattle(battleId);
        }

        return true;
    }

    public boolean startBattle(long battleId) {
        Battle battle = battleMap.get(battleId);
        if (battle == null) {
            LOGGER.warn("Battle {} not found", battleId);
            return false;
        }

        if (battle.getStatus() != BattleStatus.WAITING) {
            LOGGER.warn("Battle {} status is {}, cannot start", battleId, battle.getStatus());
            return false;
        }

        battle.setStatus(BattleStatus.STARTED);
        LOGGER.info("Battle {} started", battleId);
        notifySceneServerStartBattle(battleId);

        return true;
    }

    public boolean finishBattle(long battleId) {
        Battle battle = battleMap.get(battleId);
        if (battle == null) {
            LOGGER.warn("Battle {} not found", battleId);
            return false;
        }

        if (battle.getStatus() == BattleStatus.FINISHED) {
            LOGGER.debug("Battle {} already finished", battleId);
            return false;
        }

        battle.setStatus(BattleStatus.FINISHED);
        battle.setFinishTime(System.currentTimeMillis());
        LOGGER.info("Battle {} finished", battleId);
        notifySceneServerFinishBattle(battleId);

        return true;
    }

    /**
     * 对齐 C++ `CCSBattleMgr::OnMsgFromSS_FinishedBattle(...)`：消费 Scene 上报的战斗结果并清理 battle 归属。
     */
    public boolean completeBattleFromSceneResult(SSToCS.FinishBattle finishBattle) {
        if (finishBattle == null || !finishBattle.hasBattleid()) {
            LOGGER.warn("[BATTLE_FINISH] FinishBattle message missing battleId");
            return false;
        }

        long battleId = finishBattle.getBattleid();
        Battle battle = battleMap.get(battleId);
        if (battle == null) {
            LOGGER.warn("[BATTLE_FINISH] Battle {} not found when accepting Scene result", battleId);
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
            LOGGER.error("[BATTLE_FINISH] Battle settlement failed after accepting Scene result: battleId={}", battleId,
                e);
        }

        battleMap.remove(battleId);
        for (Long playerId : battle.getPlayers()) {
            userToBattleId.remove(playerId);
        }

        LOGGER.info(
            "[BATTLE_FINISH] Scene result accepted: battleId={}, winGrpId={}, userResults={}, settledUsers={}, duration={}ms",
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
    /**
     * 取出并移除一场孤儿战斗。
     *
     * @param battleId 战斗 ID
     * @return 被移除的战斗；不存在返回 null
     */
    public Battle takeOrphanBattle(long battleId) {
        Battle battle = battleMap.remove(battleId);
        if (battle == null) {
            return null;
        }
        for (Long playerId : battle.getPlayers()) {
            userToBattleId.remove(playerId);
        }
        releaseBattleSlot(battle);
        recycleMatchPlayers(battle);
        return battle;
    }

    public boolean removeOrphanBattle(long battleId) {
        Battle battle = takeOrphanBattle(battleId);
        if (battle == null) {
            return false;
        }
        LOGGER.warn("Orphan battle {} removed by SS reconciliation", battleId);
        return true;
    }

    /**
     * 设置战斗类型（对齐 C++ {@code CCSBattle::m_Type}）。
     *
     * @param battleId   战斗 ID
     * @param battleType 战斗类型
     */
    public void setBattleType(long battleId, com.gzc.just.play.last.war.centralserver.user.BattleType battleType) {
        Battle battle = battleMap.get(battleId);
        if (battle == null) {
            return;
        }
        battle.setBattleType(battleType);
    }

    /**
     * 把战斗内玩家推进为「异步中」并写入战斗 ID（对齐 C++ {@code CCSBattle::Start()}，
     * {@code CSBattle.cpp:121-130}：下发建战请求之前置 Async + ChangeBattleID）。
     *
     * @param battleId 战斗 ID
     */
    public void markPlayersAsync(long battleId) {
        Battle battle = battleMap.get(battleId);
        markPlayersAsync(battleId, battle == null ? java.util.List.of() : battle.getPlayers());
    }

    /**
     * 把指定玩家推进为「异步中」并写入战斗 ID（下发建战请求**之前**调用，此时战斗可能尚未登记进表）。
     *
     * @param battleId  战斗 ID
     * @param playerIds 需要推进的玩家 ID
     */
    public void markPlayersAsync(long battleId, java.util.Collection<Long> playerIds) {
        if (userService == null || playerIds == null) {
            return;
        }
        for (Long playerId : playerIds) {
            if (playerId == null || playerId <= 0) {
                continue;
            }
            com.gzc.just.play.last.war.centralserver.user.UserBattleInfo info = resolveBattleInfo(playerId);
            if (info == null) {
                continue;
            }
            if (info.getBattleState() != com.gzc.just.play.last.war.centralserver.user.BattleState.Wait) {
                LOGGER.warn("[BATTLE_FLOW] userId={} state={} not Wait before CreateBattle",
                    playerId,
                    info.getBattleState());
            }
            info.changeState(com.gzc.just.play.last.war.centralserver.user.BattleState.Async);
            info.changeBattleId(battleId);
        }
        Battle battle = battleMap.get(battleId);
        if (battle != null) {
            battle.setAsyncSinceMillis(System.currentTimeMillis());
        }
    }

    /**
     * 把战斗内玩家推进为「战斗中」（对齐 C++ {@code CCSBattle::OnCreate()}，{@code CSBattle.cpp:230-231}）。
     *
     * @param battleId 战斗 ID
     */
    public void markPlayersInBattle(long battleId) {
        forEachBattleInfo(battleId, (playerId, info) -> {
            if (info.getBattleState() != com.gzc.just.play.last.war.centralserver.user.BattleState.Async) {
                LOGGER.debug("[BATTLE_FLOW] userId={} state={} not Async when entering battle",
                    playerId,
                    info.getBattleState());
            }
            info.changeState(com.gzc.just.play.last.war.centralserver.user.BattleState.Play);
        });
        Battle battle = battleMap.get(battleId);
        if (battle != null) {
            // 进入战斗中即不再是异步态，避免超时兜底误伤
            battle.setAsyncSinceMillis(null);
        }
    }

    /**
     * 把战斗内玩家回滚到大厅（空闲 / 空闲）并清零战斗 ID（对齐 C++ 建战失败时的 {@code Abort()}，
     * {@code CSBattle.cpp:212-221} 的 {@code Clear(1)}；调用点 {@code CSBattleMgr_SSMsg.cpp:66-71}）。
     * <p>刻意不硬编码 {@code Match}：房间战 / 引导战复用同一出口时不应被改成匹配态。</p>
     *
     * @param battleId 战斗 ID
     */
    public void rollbackPlayersToLobby(long battleId) {
        forEachBattleInfo(battleId, (playerId, info) -> {
            // 对齐 C++ CCSBattle::Abort() 的 Clear(1)（CSBattle.cpp:217）：回大厅（Free/Free）且清零 battleId
            info.clear(1);
        });
    }

    /**
     * 回滚所有「停留在异步中超过阈值」的战斗（供定时任务与测试调用）。
     *
     * <p>C++ 侧无此兜底：`m_ifAsync` 从未被置 true（`CSBattle.cpp:225` 只置 false）、
     * `IfAsync()` 仅用于统计（`CSBattleMgr_RCMsg.cpp:26`）、CS 侧也没有超时扫描，
     * 因此这是刻意补齐而非复刻。</p>
     */
    public void rollbackExpiredAsyncBattles() {
        long timeoutMillis = asyncTimeoutMillis > 0 ? asyncTimeoutMillis : DEFAULT_ASYNC_TIMEOUT_MILLIS;
        long now = System.currentTimeMillis();
        for (Long battleId : new java.util.ArrayList<>(battleMap.keySet())) {
            if (battleId == null) {
                continue;
            }
            Battle battle = battleMap.get(battleId);
            if (battle == null || battle.getAsyncSinceMillis() == null) {
                continue;
            }
            long stayed = now - battle.getAsyncSinceMillis();
            if (stayed < timeoutMillis) {
                continue;
            }
            LOGGER.warn("[BATTLE_FLOW] Async state timeout, rollback: battleId={}, stayedMillis={}", battleId, stayed);
            rollbackPlayersToLobby(battleId);
            destroyBattle(battleId);
        }
    }

    /**
     * 遍历战斗内真实玩家的战斗状态并执行动作；战斗不存在或玩家信息不可得时跳过。
     *
     * @param battleId 战斗 ID
     * @param action   对（玩家 ID、战斗状态）执行的动作
     */
    private void forEachBattleInfo(long battleId,
        java.util.function.BiConsumer<Long, com.gzc.just.play.last.war.centralserver.user.UserBattleInfo> action) {
        Battle battle = battleMap.get(battleId);
        if (battle == null || userService == null) {
            return;
        }
        for (Long playerId : battle.getPlayers()) {
            if (playerId == null || playerId <= 0) {
                continue;
            }
            com.gzc.just.play.last.war.centralserver.user.UserBattleInfo info = resolveBattleInfo(playerId);
            if (info == null) {
                continue;
            }
            action.accept(playerId, info);
        }
    }

    /**
     * 回收孤儿战斗内玩家的战斗状态（对齐 C++ {@code CCSBattle::ReCreateMatch()}，
     * {@code CSBattle.cpp:451-469}）：仅对匹配类型生效，在线玩家回「匹配/等待」，
     * 离线玩家回「空闲/空闲」。SHALL NOT 触发结算，SHALL NOT 通知 SceneServer。
     *
     * @param battle 被清除的孤儿战斗
     */
    private void recycleMatchPlayers(Battle battle) {
        if (battle == null || battle.getBattleType() != com.gzc.just.play.last.war.centralserver.user.BattleType.Match) {
            return;
        }
        if (userService == null) {
            return;
        }
        int recycled = 0;
        for (Long playerId : battle.getPlayers()) {
            if (playerId == null || playerId <= 0) {
                continue;
            }
            com.gzc.just.play.last.war.centralserver.user.UserBattleInfo info = resolveBattleInfo(playerId);
            if (info == null) {
                continue;
            }
            boolean online = userService.isUserOnline(playerId);
            com.gzc.just.play.last.war.centralserver.match.team.MatchPlayer player = findMatchPlayer(playerId);
            if (online) {
                if (matchMgr != null && player != null) {
                    matchMgr.userStopTeam(player);
                }
                info.changeTypeWithState(com.gzc.just.play.last.war.centralserver.user.BattleType.Match,
                    com.gzc.just.play.last.war.centralserver.user.BattleState.Wait);
            } else {
                // 对齐 C++ ReCreateMatch 的离线分支（CSBattle.cpp:457-462）：只做 TeamStopMatch，
                // 不再调 UserRemoveTeam——它要求 BattleType==Match && BattleState==Wait（CMatchMgr.cpp:57-58），
                // 而此处玩家要么仍在 Play、要么已被 Clear，必然被拒；C++ 也是先 Clear(2) 再 UserRemoveTeam，
                // 同样无效（靠 :460/:461 两条 Assert 印证终态是 Free/Free）。
                if (matchMgr != null && player != null) {
                    matchMgr.teamStopMatch(player);
                }
                // 对齐 C++ OnFinish 的 Clear(2)：Free 类型必须走 clear，changeTypeWithState 拒绝 Free
                info.clear(2);
            }
            recycled++;
        }
        LOGGER.info("Recycled match players of orphan battle {}: recycled={}", battle.getBattleId(), recycled);
    }

    private com.gzc.just.play.last.war.centralserver.user.UserBattleInfo resolveBattleInfo(long playerId) {
        try {
            com.gzc.just.play.last.war.centralserver.user.model.User user = userService.getUserInfoObject(playerId);
            return user == null ? null : user.getBattleInfo();
        } catch (Exception e) {
            LOGGER.debug("Resolve battle info failed for user {}: {}", playerId, e.getMessage());
            return null;
        }
    }

    private com.gzc.just.play.last.war.centralserver.match.team.MatchPlayer findMatchPlayer(long playerId) {
        if (matchMgr == null) {
            return null;
        }
        for (com.gzc.just.play.last.war.centralserver.match.team.MatchTeam team : matchMgr.getAllTeamMap().values()) {
            if (team == null) {
                continue;
            }
            for (com.gzc.just.play.last.war.centralserver.match.team.MatchPlayer player : team.getPlayers()) {
                if (player != null && player.getUserId() == playerId) {
                    return player;
                }
            }
        }
        return null;
    }

    public void destroyBattle(long battleId) {
        Battle battle = battleMap.remove(battleId);
        if (battle != null) {
            for (Long playerId : battle.getPlayers()) {
                userToBattleId.remove(playerId);
            }
            releaseBattleSlot(battle);
            LOGGER.info("Battle {} destroyed", battleId);
            notifySceneServerDestroyBattle(battleId);
        }
    }

    /**
     * 回收实例承载计数（对齐 C++ CCSSSInfo::AddBattleNum 的反向动作；C++ 全库无 -1 调用点，此处刻意补齐）。
     *
     * @param battle 被销毁的战斗；归属未登记时不动任何计数
     */
    private void releaseBattleSlot(Battle battle) {
        if (battle == null || battle.getSsId() == null || sceneServerRegistry == null) {
            return;
        }
        sceneServerRegistry.addBattleNum(battle.getSsId(), -1);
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

        LOGGER.info("Room {} created by player {}", roomId, creatorId);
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

        LOGGER.info("BattleRoom {} created with {} players, mapId: {}", roomId, playerIds.size(), mapId);
        return room;
    }

    public BattleRoom getRoom(long roomId) {
        return battleRoomMap.get(roomId);
    }

    public void destroyRoom(long roomId) {
        BattleRoom room = battleRoomMap.remove(roomId);
        if (room != null) {
            userToRoomId.remove(room.getCreatorId());
            LOGGER.info("Room {} destroyed", roomId);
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
            LOGGER.info("Cleaning up expired battle {}", battleId);
            destroyBattle(battleId);
        }
    }

    private void notifySceneServerCreateBattle(Battle battle) {
        LOGGER.debug("Notifying SceneServer to create battle {}", battle.getBattleId());
    }

    private void notifySceneServerPlayerJoined(long battleId, long userId) {
        LOGGER.debug("Notifying SceneServer player {} joined battle {}", userId, battleId);
    }

    private void notifySceneServerPlayerLeft(long battleId, long userId) {
        LOGGER.debug("Notifying SceneServer player {} left battle {}", userId, battleId);
    }

    private void notifySceneServerStartBattle(long battleId) {
        LOGGER.debug("Notifying SceneServer battle {} started", battleId);
    }

    private void notifySceneServerFinishBattle(long battleId) {
        LOGGER.debug("Notifying SceneServer battle {} finished", battleId);
    }

    private void notifySceneServerDestroyBattle(long battleId) {
        LOGGER.debug("Notifying SceneServer battle {} destroyed", battleId);
    }

    public enum BattleResult {
        WIN, LOSE, DRAW, TIMEOUT
    }
}
