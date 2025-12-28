package com.gzc.just.play.last.war.sceneserver.battle.service;

import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleRecord;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.processor.VirtualThreadBattleMessageProcessor;
import io.netty.channel.Channel;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;


/**
 * 战斗业务服务层
 * 重构版本：使用EnhancedBattleSessionManager管理战斗会话
 * 处理战斗相关的业务逻辑
 */
@Service
public class BattleService {
    
    private static final Logger log = LoggerFactory.getLogger(BattleService.class);

    public static final long SELECT_HERO_DURATION_MS = 60_000L;
    public static final long SELECT_RUNE_DURATION_MS = 10_000L;
    public static final long LOADING_DURATION_MS = 15_000L;

    
    @Autowired
    private EnhancedBattleSessionManager enhancedBattleSessionManager;




    @Autowired
    private com.gzc.just.play.last.war.sceneserver.network.broadcast.MessageBroadcaster messageBroadcaster;

    @Autowired
    private com.gzc.just.play.last.war.sceneserver.gs.GateServerManager gateServerManager;

    @PostConstruct
    public void startBroadcaster() {
        if (messageBroadcaster != null) {
            messageBroadcaster.start();
        }
    }

    
    /**
     * 创建新的战斗
     */


    public BattleInfo createBattle(BattleInfo.BattleType battleType,
                                   Integer mapId,
                                   Integer maxPlayers,
                                   List<Long> team1Players,
                                   List<Long> team2Players) {
        BattleInfo battle = enhancedBattleSessionManager.createBattle(battleType, mapId, maxPlayers);
        
        battle.setTeam1Players(team1Players != null ? team1Players : new ArrayList<>());
        battle.setTeam2Players(team2Players != null ? team2Players : new ArrayList<>());
        
        log.info("创建战斗会话: battleId={}, type={}", battle.getBattleId(), battleType);
        
        return battle;
    }
    
    /**
     * 玩家加入战斗
     */
    public boolean joinBattle(Long battleId, Long userId, String nickname, Long characterId) {
        BattleInfo battle = enhancedBattleSessionManager.getBattleInfo(battleId);
        if (battle == null) {
            log.warn("战斗不存在: battleId={}", battleId);
            return false;
        }
        
        if (battle.isFull()) {
            log.warn("战斗已满: battleId={}", battleId);
            return false;
        }
        
        if (battle.getStatus() != BattleInfo.BattleStatus.WAITING) {
            log.warn("战斗状态不对，无法加入: battleId={}, status={}", battleId, battle.getStatus());
            return false;
        }
        
        // 创建用户信息
        BattleUserInfo userInfo = new BattleUserInfo();
        userInfo.setUserId(userId);
        userInfo.setNickname(nickname);
        userInfo.setCharacterId(characterId);
        // 注意：BattleUserInfo类没有setJoinTime方法，这个设置可能需要在其他地方处理
        
        // 将玩家加入战斗会话
        boolean success = enhancedBattleSessionManager.addPlayerToBattle(battleId, userInfo);
        
        if (success) {
            log.info("玩家加入战斗会话: userId={}, battleId={}", userId, battleId);
        } else {
            log.warn("玩家加入战斗失败: userId={}, battleId={}", userId, battleId);
        }
        
        return success;
    }
    
    /**
     * 玩家离开战斗
     */
    public boolean leaveBattle(Long userId) {
        BattleInfo battle = enhancedBattleSessionManager.getUserBattleInfo(userId);
        if (battle == null) {
            log.warn("玩家不在任何战斗中: userId={}", userId);
            return false;
        }
        
        Long battleId = battle.getBattleId();
        
        // 从战斗会话中移除玩家
        enhancedBattleSessionManager.removePlayerFromBattle(userId);
        
        log.info("玩家离开战斗会话: userId={}, battleId={}", userId, battleId);
        
        return true;
    }
    
    /**
     * 开始战斗
     */
    public boolean startBattle(Long battleId) {
        BattleInfo battle = enhancedBattleSessionManager.getBattleInfo(battleId);
        if (battle == null) {
            log.warn("战斗不存在: battleId={}", battleId);
            return false;
        }
        
        if (battle.getStatus() != BattleInfo.BattleStatus.WAITING) {
            log.warn("战斗状态不对，无法开始: battleId={}, status={}", battleId, battle.getStatus());
            return false;
        }
        
        if (battle.getPlayerCount() < 2) {
            log.warn("战斗人数不足，无法开始: battleId={}, playerCount={}", battleId, battle.getPlayerCount());
            return false;
        }
        
        // 开始战斗会话
        boolean success = enhancedBattleSessionManager.startBattle(battleId);
        
        if (success) {
            log.info("战斗开始: battleId={}", battleId);
        } else {
            log.warn("战斗开始失败: battleId={}", battleId);
        }
        
        return success;
    }

    /**
     * 确保战斗存在（用于处理遗漏的 CreateBattle 场景）。
     */
    public BattleInfo ensureBattleForEnter(Long battleId, Long userId) {
        BattleInfo existing = enhancedBattleSessionManager.getBattleInfo(battleId);
        if (existing != null) {
            return existing;
        }
        // 兜底创建占位战斗，防止进入战斗流程缺 session
        int defaultMapId = 1002;
        BattleInfo battle = enhancedBattleSessionManager.createBattleWithId(
                battleId,
                BattleInfo.BattleType.PVP,
                defaultMapId,
                10
        );
        long now = System.currentTimeMillis();
        battle.setStatus(BattleInfo.BattleStatus.SELECTING_HERO);
        battle.setStateStartTime(now);
        battle.setSelectHeroDeadline(now + SELECT_HERO_DURATION_MS);
        battle.setSelectRuneDeadline(now + SELECT_HERO_DURATION_MS + SELECT_RUNE_DURATION_MS);
        battle.setLoadingDeadline(null);
        battle.setStartTime(now);

        // 将当前用户加入战斗，保证后续路由可用
        if (userId != null) {
            BattleUserInfo bu = new BattleUserInfo();
            bu.setBattleId(battleId);
            bu.setUserId(userId);
            bu.setNickname("Player_" + userId);
            enhancedBattleSessionManager.addPlayerToBattle(battleId, bu);
        }
        log.warn("CreateBattle miss detected, created placeholder battleId={} for user {}", battleId, userId);
        return battle;
    }
    
    /**
     * 结束战斗
     */

    public boolean endBattle(Long battleId) {
        BattleInfo battle = enhancedBattleSessionManager.getBattleInfo(battleId);
        if (battle == null) {
            log.warn("战斗不存在: battleId={}", battleId);
            return false;
        }
        
        // 结束战斗会话
        enhancedBattleSessionManager.endBattle(battleId);
        
        log.info("战斗结束: battleId={}", battleId);
        
        return true;
    }
    
    /**
     * 提交战斗操作
     */
    public boolean submitBattleAction(Long userId, int actionId, byte[] actionData) {
        BattleInfo battle = enhancedBattleSessionManager.getUserBattleInfo(userId);
        if (battle == null) {
            log.warn("玩家不在任何战斗中，无法提交操作: userId={}", userId);
            return false;
        }
        
        Long battleId = battle.getBattleId();
        
        // 提交操作到战斗会话
        boolean success = enhancedBattleSessionManager.submitBattleMessage(battleId, userId, actionId, actionData);
        
        if (!success) {
            log.warn("提交战斗操作失败: userId={}, battleId={}, actionId={}", userId, battleId, actionId);
        }
        
        return success;
    }
    
    /**
     * 获取战斗信息
     */
    public BattleInfo getBattleInfo(Long battleId) {
        return enhancedBattleSessionManager.getBattleInfo(battleId);
    }
    
    /**
     * 获取玩家所在的战斗信息
     */
    public BattleInfo getUserBattle(Long userId) {
        return enhancedBattleSessionManager.getUserBattleInfo(userId);
    }
    
    /**
     * 获取所有活跃战斗列表
     */
    public List<BattleInfo> getActiveBattles() {
        return enhancedBattleSessionManager.getActiveBattles();
    }
    
    /**
     * 获取战斗记录
     */
    public List<BattleRecord> getBattleRecords(Long battleId) {
        // 这里可以从数据库或其他存储中获取战斗记录
        // 暂时返回空列表
        return new ArrayList<>();
    }
    
    /**
     * 获取战斗统计信息
     */
    public Object getBattleStats(Long battleId) {
        BattleInfo battle = enhancedBattleSessionManager.getBattleInfo(battleId);
        if (battle == null) {
            return null;
        }
        
        // 构造统计信息
        java.util.Map<String, Object> stats = new java.util.HashMap<>();
        stats.put("battleId", battle.getBattleId());
        stats.put("battleType", battle.getBattleType());
        stats.put("mapId", battle.getMapId());
        stats.put("status", battle.getStatus());
        stats.put("playerCount", battle.getPlayerCount());
        stats.put("maxPlayers", battle.getMaxPlayers());
        stats.put("startTime", battle.getStartTime());
        stats.put("duration", battle.getDuration());
        
        return stats;
    }
    
    /**
     * 处理玩家断开连接
     */
    public void handlePlayerDisconnection(Long userId) {
        BattleInfo battle = enhancedBattleSessionManager.getUserBattleInfo(userId);
        if (battle != null) {
            Long battleId = battle.getBattleId();
            enhancedBattleSessionManager.removePlayerFromBattle(userId);
            log.info("玩家断开连接，从战斗中移除: userId={}, battleId={}", userId, battleId);
        }
    }
    
    /**
     * 记录玩家击杀
     */
    public boolean recordPlayerKill(Long attackerId, Long victimId) {
        try {
            // 获取攻击者和受害者信息
            BattleUserInfo attacker = getPlayerBattleStats(attackerId);
            BattleUserInfo victim = getPlayerBattleStats(victimId);
            
            if (attacker == null || victim == null) {
                log.warn("记录击杀失败：攻击者或受害者信息不存在 attackerId={}, victimId={}", 
                         attackerId, victimId);
                return false;
            }
            
            // 在实际实现中，这里应该更新战斗统计
            // 例如：增加击杀数、更新战绩等
            log.debug("记录玩家击杀：攻击者={}, 受害者={}", attackerId, victimId);
            return true;
        } catch (Exception e) {
            log.error("记录玩家击杀异常", e);
            return false;
        }
    }
    
    /**
     * 处理玩家受到伤害
     */
    public boolean playerTakeDamage(Long userId, Integer damage) {
        try {
            BattleUserInfo playerInfo = getPlayerBattleStats(userId);
            if (playerInfo == null) {
                log.warn("处理玩家伤害失败：玩家信息不存在 userId={}", userId);
                return false;
            }
            
            // 在实际实现中，这里应该处理玩家受伤逻辑
            // 例如：减少血量、检查死亡等
            log.debug("玩家受到伤害：userId={}, damage={}", userId, damage);
            return true;
        } catch (Exception e) {
            log.error("处理玩家伤害异常", e);
            return false;
        }
    }
    
    /**
     * 玩家尝试选择英雄 (广播给其他人但不锁定)
     */
    public boolean trySelectHero(Long userId, int heroId) {
        BattleUserInfo userInfo = getPlayerBattleStats(userId);
        if (userInfo == null) {
            log.warn("[BATTLE_FLOW] trySelectHero failed: userInfo is null for userId={} heroId={}", userId, heroId);
            return false;
        }

        BattleInfo battle = getUserBattle(userId);
        if (battle == null) {
            log.warn("[BATTLE_FLOW] trySelectHero failed: battle is null for userId={} heroId={}", userId, heroId);
            return false;
        }

        if (!canSelectHero(battle, userInfo, heroId, true)) {
            log.warn("[BATTLE_FLOW] trySelectHero rejected: battleId={}, status={}, userId={}, heroId={}, heroChoosed={}, currentHero={}",
                    battle.getBattleId(), battle.getStatus(), userId, heroId, userInfo.getHeroChoosed(), userInfo.getCharacterTypeId());
            return false;
        }

        userInfo.setCharacterTypeId(heroId);

        if (log.isDebugEnabled()) {
            log.debug("[BATTLE_FLOW] trySelectHero ok: battleId={}, userId={}, pos={}, heroId={}",
                    battle.getBattleId(), userId, userInfo.getPosition(), heroId);
        }

        // 广播 TryToChooseHero 消息
        com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.TryToChooseHero.Builder builder =
            com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.TryToChooseHero.newBuilder();
        builder.setMsgid(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyTryToChooseHero);
        builder.setPos(userInfo.getPosition() != null ? userInfo.getPosition() : 0);
        builder.setHeroid(heroId);

        broadcastToBattle(battle, builder.build(), com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyTryToChooseHero_VALUE);
        return true;
    }

    /**
     * 玩家确认选择英雄 (锁定)
     */
    public boolean selectHero(Long userId, int heroId) {
        BattleUserInfo userInfo = getPlayerBattleStats(userId);
        if (userInfo == null) {
            log.warn("selectHero failed: userInfo is null for userId={}", userId);
            return false;
        }
        
        BattleInfo battle = getUserBattle(userId);
        if (battle == null) {
            log.warn("selectHero failed: battle is null for userId={}", userId);
            return false;
        }
        
        if (!canSelectHero(battle, userInfo, heroId, false)) {
            log.warn("selectHero failed: canSelectHero returned false for userId={} heroId={}", userId, heroId);
            return false;
        }
        
        userInfo.setCharacterTypeId(heroId);
        userInfo.setHeroChoosed(true);
        
        // 广播 HeroInfo (NotifyBattleHeroInfo) 消息
        com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HeroInfo.Builder builder = 
            com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HeroInfo.newBuilder();
        builder.setMsgid(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleHeroInfo);
        
        com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HeroPosInfo.Builder posBuilder = 
            com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HeroPosInfo.newBuilder();
        posBuilder.setPos(userInfo.getPosition() != null ? userInfo.getPosition() : 0);
        posBuilder.setHeroid(heroId);
        
        builder.setHeroposinfo(posBuilder);
        
        broadcastToBattle(battle, builder.build(), com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleHeroInfo_VALUE);

        // 如果所有玩家均已锁定英雄，立即进入加载阶段并广播状态 3
        boolean allChosen = battle.getBattleUsers().stream().allMatch(u -> Boolean.TRUE.equals(u.getHeroChoosed()));
        log.info("Check battle state transition: battleId={}, status={}, allChosen={}, users={}", 
                battle.getBattleId(), battle.getStatus(), allChosen, battle.getBattleUsers().size());
        for (BattleUserInfo u : battle.getBattleUsers()) {
            log.info("  Player {}: heroChoosed={}", u.getUserId(), u.getHeroChoosed());
        }
        if (allChosen && battle.getStatus() == BattleInfo.BattleStatus.SELECTING_HERO) {
            long now = System.currentTimeMillis();
            battle.setStatus(BattleInfo.BattleStatus.LOADING);
            battle.setStateStartTime(now);
            battle.setLoadingDeadline(now + LOADING_DURATION_MS);
            broadcastBattleStateChange(battle, 3, calcTimeLeftSeconds(battle.getLoadingDeadline(), now));
            
            // 调试：强制再发一次状态 3，确保客户端收到
            broadcastBattleStateChange(battle, 3, calcTimeLeftSeconds(battle.getLoadingDeadline(), now));
        } else {
            log.warn("Not all players chosen or wrong status: allChosen={}, status={}", allChosen, battle.getStatus());
        }

        return true;
    }


    private boolean canSelectHero(BattleInfo battle, BattleUserInfo userInfo, int heroId, boolean checkChange) {

        // 仅在选人阶段允许
        if (battle.getStatus() != BattleInfo.BattleStatus.SELECTING_HERO) {
            log.warn("Cannot select hero: battle {} is in status {}, expected SELECTING_HERO", battle.getBattleId(), battle.getStatus());
            return false;
        }

        if (Boolean.TRUE.equals(userInfo.getHeroChoosed())) {
            log.warn("Cannot select hero: player {} already confirmed selection", userInfo.getUserId());
            return false;
        }

        if (heroId <= 0) {
            log.warn("Cannot select hero: invalid heroId {}", heroId);
            return false;
        }

        // 允许同队重复英雄，避免因随机重复导致状态阻塞
        // 即使请求相同的英雄，也应允许通过（幂等性），以便触发广播回包
        if (checkChange && userInfo.getCharacterTypeId() != null && userInfo.getCharacterTypeId() == heroId) {
            log.info("Player {} try select same hero {}, proceed to broadcast", userInfo.getUserId(), heroId);
            return true; 
        }

        return true;
    }


    /**
     * 处理战斗心跳
     */
    public void processBattleHeartbeat() {
        enhancedBattleSessionManager.onHeartbeat();
        long now = System.currentTimeMillis();
        for (BattleInfo battle : enhancedBattleSessionManager.getAllBattleInfos()) {
            if (battle == null) continue;
            switch (battle.getStatus()) {
                case SELECTING_HERO -> handleSelectHeroPhase(battle, now);
                case LOADING -> handleLoadingPhase(battle, now);
                default -> {
                }
            }
        }
    }
    
    private void handleSelectHeroPhase(BattleInfo battle, long now) {
        Long deadline = battle.getSelectHeroDeadline();
        boolean allChosen = battle.getBattleUsers().stream().allMatch(u -> Boolean.TRUE.equals(u.getHeroChoosed()));
        if ((deadline != null && now >= deadline) || allChosen) {
            // 进入加载阶段
            battle.setStatus(BattleInfo.BattleStatus.LOADING);
            battle.setStateStartTime(now);
            battle.setLoadingDeadline(now + LOADING_DURATION_MS);
            broadcastBattleStateChange(battle, 3, calcTimeLeftSeconds(battle.getLoadingDeadline(), now));
        }
    }

    private void handleLoadingPhase(BattleInfo battle, long now) {
        boolean allLoaded = battle.getBattleUsers().stream().allMatch(u -> Boolean.TRUE.equals(u.getLoadComplete()));
        boolean timeout = battle.getLoadingDeadline() != null && now >= battle.getLoadingDeadline();
        if (allLoaded || timeout) {
            battle.setStatus(BattleInfo.BattleStatus.IN_PROGRESS);
            battle.setStartTime(now);
            broadcastBattleStateChange(battle, 5, 0);
        }
    }

    /**
     * 处理玩家加载完成（事件驱动，避免仅依赖心跳）
     */
    public void markPlayerLoadComplete(Long userId) {
        BattleUserInfo userInfo = getPlayerBattleStats(userId);
        if (userInfo == null) {
            log.warn("处理加载完成失败：玩家信息不存在 userId={}", userId);
            return;
        }
        userInfo.setLoadComplete(true);

        BattleInfo battle = getUserBattle(userId);
        if (battle == null) {
            log.warn("处理加载完成失败：战斗不存在 userId={}", userId);
            return;
        }

        boolean allLoaded = battle.getBattleUsers().stream().allMatch(u -> Boolean.TRUE.equals(u.getLoadComplete()));
        if (allLoaded && battle.getStatus() == BattleInfo.BattleStatus.LOADING) {
            long now = System.currentTimeMillis();
            battle.setStatus(BattleInfo.BattleStatus.IN_PROGRESS);
            battle.setStartTime(now);
            broadcastBattleStateChange(battle, 5, 0);
        }
    }

    private void broadcastBattleStateChange(BattleInfo battle, int state, int timeLeftSec) {
        log.info("Broadcast battle state change: battleId={}, state={}, timeLeftSec={}", battle != null ? battle.getBattleId() : "null", state, timeLeftSec);

        if (battle == null) return;
        var msg = com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.BattleStateChange.newBuilder()
                .setMsgid(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleStateChange)
                .setState(state)
                .setStatetimeleft(Math.max(0, timeLeftSec))
                .build();

        broadcastToBattle(battle, msg,
                com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleStateChange_VALUE);
    }


    private int calcTimeLeftSeconds(Long deadline, long now) {
        if (deadline == null) return 0;
        long left = deadline - now;
        return (int) Math.max(0, left / 1000);
    }
    
    /**
     * 获取活跃战斗数量
     */
    public int getActiveBattleCount() {
        return enhancedBattleSessionManager.getActiveBattleCount();
    }
    
    /**
     * 获取玩家战斗统计信息
     */
    public BattleUserInfo getPlayerBattleStats(Long userId) {
        BattleInfo battle = enhancedBattleSessionManager.getUserBattleInfo(userId);
        if (battle == null) {
            return null;
        }
        
        // 查找用户信息
        for (BattleUserInfo user : battle.getBattleUsers()) {
            if (user.getUserId().equals(userId)) {
                return user;
            }
        }
        
        return null;
    }

    private void broadcastToBattle(BattleInfo battle, com.google.protobuf.Message msg, int otherMsgId) {
        if (battle == null) return;

        String msgStr = new String(msg.toByteArray(), java.nio.charset.StandardCharsets.ISO_8859_1);

        // 方案A：按 userId -> gsid 分组定向发送（只给战斗里相关 GateServer 推送）
        java.util.Map<Integer, java.util.List<BattleUserInfo>> usersByGsid = new java.util.HashMap<>();
        java.util.List<BattleUserInfo> fallbackUsers = new java.util.ArrayList<>();

        for (BattleUserInfo u : battle.getBattleUsers()) {
            if (u.getUserId() == null) {
                continue;
            }
            Integer gsid = enhancedBattleSessionManager.getUserGateServerId(u.getUserId());
            if (gsid == null) {
                fallbackUsers.add(u);
                continue;
            }
            com.gzc.just.play.last.war.sceneserver.gs.GateServerInfo gsInfo = gateServerManager.getGateServer(gsid);
            if (gsInfo == null || gsInfo.getChannel() == null || !gsInfo.getChannel().isActive()) {
                fallbackUsers.add(u);
                continue;
            }
            usersByGsid.computeIfAbsent(gsid, k -> new java.util.ArrayList<>()).add(u);
        }

        int sentGsCount = 0;
        int sentGsUsers = 0;

        for (java.util.Map.Entry<Integer, java.util.List<BattleUserInfo>> entry : usersByGsid.entrySet()) {
            int gsid = entry.getKey();
            java.util.List<BattleUserInfo> users = entry.getValue();

            com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS.OrderPostToGC.Builder orderBuilder =
                    com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS.OrderPostToGC.newBuilder()
                            .setMsgid(com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC)
                            .setOthermsgid(otherMsgId)
                            .setOthermsg(msgStr);

            for (BattleUserInfo uu : users) {
                orderBuilder.addUsernetinfo(
                        com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                                .setGcnid(uu.getUserId().intValue())
                                .build()
                );
            }

            var order = orderBuilder.build();
            com.gzc.just.play.last.war.sceneserver.gs.GateServerInfo gsInfo = gateServerManager.getGateServer(gsid);
            if (gsInfo != null && gsInfo.getChannel() != null && gsInfo.getChannel().isActive()) {
                gateServerManager.sendToGateServer(gsInfo.getChannel(),
                        com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE,
                        order.toByteArray());
                sentGsCount++;
                sentGsUsers += users.size();
            } else {
                // 理论上不会到这里；兜底
                fallbackUsers.addAll(users);
            }
        }

        // 方案B：按 userId -> GateChannel 分组回推（AllInOne/未注册GS/路由缺失时兜底）
        java.util.Map<Channel, java.util.List<BattleUserInfo>> usersByChannel = new java.util.HashMap<>();
        for (BattleUserInfo u : fallbackUsers) {
            if (u.getUserId() == null) continue;
            Channel ch = enhancedBattleSessionManager.getUserGateChannel(u.getUserId());
            if (ch == null || !ch.isActive()) {
                continue;
            }
            usersByChannel.computeIfAbsent(ch, k -> new java.util.ArrayList<>()).add(u);
        }

        int sentChannelCount = 0;
        int sentChannelUsers = 0;
        for (java.util.Map.Entry<Channel, java.util.List<BattleUserInfo>> entry : usersByChannel.entrySet()) {
            Channel ch = entry.getKey();
            java.util.List<BattleUserInfo> users = entry.getValue();

            com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS.OrderPostToGC.Builder orderBuilder =
                    com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS.OrderPostToGC.newBuilder()
                            .setMsgid(com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC)
                            .setOthermsgid(otherMsgId)
                            .setOthermsg(msgStr);

            for (BattleUserInfo uu : users) {
                orderBuilder.addUsernetinfo(
                        com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                                .setGcnid(uu.getUserId().intValue())
                                .build()
                );
            }

            var order = orderBuilder.build();
            NetUtils.sendMsg(ch,
                    com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE,
                    order);
            sentChannelCount++;
            sentChannelUsers += users.size();
        }

        // 关键通知打 info，便于定位“OK了但没回推”的问题
        if (otherMsgId == com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyTryToChooseHero_VALUE
                || otherMsgId == com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleHeroInfo_VALUE
                || otherMsgId == com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleStateChange_VALUE) {
            log.info("[BATTLE_FLOW] broadcastToBattle: battleId={}, otherMsgId={}, usersTotal={}, gsTargets={}, gsUsers={}, chTargets={}, chUsers={}",
                    battle.getBattleId(), otherMsgId, battle.getBattleUsers().size(), sentGsCount, sentGsUsers, sentChannelCount, sentChannelUsers);
        }
    }

}