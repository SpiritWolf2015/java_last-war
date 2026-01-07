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

    /**
     * 阶段D（最小闭环）：IN_PROGRESS 自动结算时间。
     *
     * 说明：后续会替换为真正的胜负判定/投降/全灭规则。
     */
    public static final long IN_PROGRESS_AUTO_FINISH_MS = 30_000L;

    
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

        finishBattle(battle, System.currentTimeMillis(), "apiEndBattle");
        return true;
    }

    /**
     * 管理/调试用：强制把 battle 推进到 IN_PROGRESS。
     *
     * 说明：这是为了替换旧 `BattleManager.startBattle` 的示例 handler（msgId=1004）。
     * 正常线上流程仍应按 SELECTING_HERO -> LOADING -> IN_PROGRESS 的规则推进。
     */
    public boolean forceStartBattle(Long battleId, String reason) {
        BattleInfo battle = enhancedBattleSessionManager.getBattleInfo(battleId);
        if (battle == null) {
            return false;
        }

        long now = System.currentTimeMillis();

        // 补齐状态，避免进入失败
        if (battle.getBattleUsers() != null) {
            for (BattleUserInfo u : battle.getBattleUsers()) {
                if (u == null) {
                    continue;
                }
                u.setHeroChoosed(true);
                u.setLoadComplete(true);
            }
        }

        // 如果还在选人阶段，先推进到 LOADING（语义更贴近原流程）
        if (battle.getStatus() == BattleInfo.BattleStatus.SELECTING_HERO) {
            battle.setStatus(BattleInfo.BattleStatus.LOADING);
            battle.setStateStartTime(now);
            battle.setLoadingDeadline(now);
            broadcastBattleStateChange(battle, 3, 0);
        }

        enterInProgress(battle, now, "forceStart:" + (reason == null ? "" : reason));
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
            if (log.isDebugEnabled()) {
                log.debug("selectHero rejected: userId={} heroId={} status={}", userId, heroId, battle.getStatus());
            }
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

        if (allChosen && battle.getStatus() == BattleInfo.BattleStatus.SELECTING_HERO) {
            long now = System.currentTimeMillis();
            battle.setStatus(BattleInfo.BattleStatus.LOADING);
            battle.setStateStartTime(now);
            battle.setLoadingDeadline(now + LOADING_DURATION_MS);
            broadcastBattleStateChange(battle, 3, calcTimeLeftSeconds(battle.getLoadingDeadline(), now));
        } else {
            // 这里经常出现：某个玩家还没选完 or 并发状态已推进（例如 deadline 推进），属于正常竞态，避免刷 WARN
            if (log.isDebugEnabled()) {
                log.debug("Not all players chosen or wrong status: allChosen={}, status={}", allChosen, battle.getStatus());
            }
        }

        return true;
    }


    private boolean canSelectHero(BattleInfo battle, BattleUserInfo userInfo, int heroId, boolean checkChange) {

        // 仅在选人阶段允许
        if (battle.getStatus() != BattleInfo.BattleStatus.SELECTING_HERO) {
            // robot/all-in-one 场景下可能出现迟到包（例如 deadline 已推进到 LOADING），不视为异常
            if (log.isDebugEnabled()) {
                log.debug("Cannot select hero: battle {} is in status {}, expected SELECTING_HERO", battle.getBattleId(), battle.getStatus());
            }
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
                case IN_PROGRESS -> handleInProgressPhase(battle, now);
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
            enterInProgress(battle, now, allLoaded ? "allLoaded" : "timeout");
        }
    }

    private void handleInProgressPhase(BattleInfo battle, long now) {
        if (battle == null || battle.getBattleId() == null) {
            return;
        }

        Long startTime = battle.getStartTime();
        if (startTime == null || startTime <= 0) {
            return;
        }

        // 正式开打后：胜负判定（最小版本：某一方全部英雄 HP<=0 则另一方胜）
        Integer winnerTeamId = determineWinnerTeamIfAny(battle);
        if (winnerTeamId != null) {
            battle.setWinnerTeamId(winnerTeamId);
            finishBattle(battle, now, "teamEliminated:winner=" + winnerTeamId);
            return;
        }

        // 阶段D最小闭环：超时自动结算
        if ((now - startTime) >= IN_PROGRESS_AUTO_FINISH_MS) {
            finishBattle(battle, now, "autoTimeout");
        }
    }

    private Integer determineWinnerTeamIfAny(BattleInfo battle) {
        if (battle == null || battle.getBattleUsers() == null || battle.getBattleUsers().isEmpty()) {
            return null;
        }

        int aliveTeam1 = 0;
        int aliveTeam2 = 0;

        for (BattleUserInfo u : battle.getBattleUsers()) {
            if (u == null) {
                continue;
            }
            if (Boolean.TRUE.equals(u.getIsObserver())) {
                continue;
            }

            int teamId = (u.getTeamId() != null) ? u.getTeamId() : 1;
            int hp = (u.getCurrentHealth() != null) ? u.getCurrentHealth() : 0;
            boolean alive = hp > 0;

            if (!alive) {
                continue;
            }

            if (teamId == 2) {
                aliveTeam2++;
            } else {
                aliveTeam1++;
            }
        }

        if (aliveTeam1 > 0 && aliveTeam2 == 0) {
            return 1;
        }
        if (aliveTeam2 > 0 && aliveTeam1 == 0) {
            return 2;
        }
        return null;
    }

    private void finishBattle(BattleInfo battle, long now, String reason) {
        if (battle == null || battle.getBattleId() == null) {
            return;
        }

        if (battle.getStatus() == BattleInfo.BattleStatus.FINISHED || battle.getStatus() == BattleInfo.BattleStatus.CANCELLED) {
            return;
        }

        long battleId = battle.getBattleId();

        try {
            // 1) 广播结束状态（客户端使用 7 表示结束）
            broadcastBattleStateChange(battle, 7, 0);

            // 2) 广播 BattleFinish
            com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.BattleFinish finish =
                    com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.BattleFinish.newBuilder()
                            .setMsgid(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleFinish)
                            .setBulidguid(battleId)
                            .build();
            broadcastToBattle(battle, finish,
                    com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleFinish_VALUE);

            log.info("[BATTLE_FINISH] broadcasted: battleId={}, reason={}", battleId, reason);

        } catch (Exception e) {
            log.error("[BATTLE_FINISH] broadcast failed: battleId={} reason={}", battleId, reason, e);
        }

        // 3) 清理 battle session/映射
        enhancedBattleSessionManager.endBattle(battleId);

        // 4) battle 对象会在 manager 内被移除；此处仅记日志
        log.info("[BATTLE_FINISH] ended: battleId={}, reason={}, now={}", battleId, reason, now);
    }

    /**
     * 进入 IN_PROGRESS 的统一入口（收敛心跳推进与事件推进），保证：
     * - 状态切换与广播
     * - 一次性 bootstrap（生成与入场）
     * - 启动 BattleSession tick
     */
    private void enterInProgress(BattleInfo battle, long now, String reason) {
        if (battle == null) {
            return;
        }

        // 幂等保护：避免重复广播，但允许补齐 bootstrap / 启动 tick
        if (battle.getStatus() == BattleInfo.BattleStatus.IN_PROGRESS) {
            bootstrapBattleWorldIfNeeded(battle, "reenter:" + reason);

            var session = enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
            if (session != null) {
                session.startBattle();
            }
            return;
        }

        battle.setStatus(BattleInfo.BattleStatus.IN_PROGRESS);
        battle.setStartTime(now);
        broadcastBattleStateChange(battle, 5, 0);

        bootstrapBattleWorldIfNeeded(battle, reason);

        // 关键：业务状态进入 IN_PROGRESS 后，同步启动 BattleSession 的战斗循环（否则不会 tick）。
        var session = enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
        if (session != null) {
            session.startBattle();
        } else {
            log.warn("[BATTLE_FLOW] BattleSession missing when starting battle: battleId={}", battle.getBattleId());
        }
    }

    /**
     * 对齐 C++ CSSBattle::CheckLoadingTimeOut 的“一次性生成与入场”。
     *
     * 当前阶段目标：先做到客户端可见（GOAppear + 基础 HP/MP/heroInfo），后续阶段再补齐地图刷怪/AI/同步。
     */
    private void bootstrapBattleWorldIfNeeded(BattleInfo battle, String reason) {
        if (battle == null) {
            return;
        }
        if (battle.isInProgressInitialized()) {
            return;
        }

        // 先置位，保证并发路径幂等（即使后续失败也避免重复刷屏；需要重试可手工重置）
        battle.setInProgressInitialized(true);

        try {
            long battleId = battle.getBattleId() != null ? battle.getBattleId() : -1L;
            if (battleId <= 0) {
                log.warn("[BATTLE_BOOTSTRAP] skip: invalid battleId, reason={}", reason);
                return;
            }

            var session = enhancedBattleSessionManager.getBattleSession(battleId);

            // 1) GOAppear（对象出现）
            var appearBuilder = com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.GOAppear.newBuilder()
                    .setMsgid(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear);

            // 2) HP/MP Info
            var hpBuilder = com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.NotifyHPInfo.newBuilder()
                    .setMsgid(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyHPInfo);
            var mpBuilder = com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.NotifyMPInfo.newBuilder()
                    .setMsgid(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyMPInfo);

            java.util.List<com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.NotifyHeroInfo> heroInfos = new java.util.ArrayList<>();

            int idx = 0;
            for (BattleUserInfo u : battle.getBattleUsers()) {
                if (u == null || u.getUserId() == null) {
                    continue;
                }

                long playerGuid = u.getUserId();
                long objGuid = calcHeroObjGuid(battleId, idx++);

                int teamId = u.getTeamId() != null ? u.getTeamId() : 1;
                int camp = teamId; // 先用 teamId 作为 camp（后续可对齐 C++ camp 规则）

                int heroTypeId = (u.getCharacterTypeId() != null && u.getCharacterTypeId() > 0) ? u.getCharacterTypeId() : 10001;
                int slot = u.getPosition() != null ? u.getPosition() : 0;

                int x = calcSpawnX(teamId, slot);
                int z = calcSpawnZ(teamId, slot);
                int angle = calcSpawnAngle(teamId);

                int maxHp = (u.getMaxHealth() != null && u.getMaxHealth() > 0) ? u.getMaxHealth() : 1000;
                int curHp = (u.getCurrentHealth() != null && u.getCurrentHealth() > 0) ? u.getCurrentHealth() : maxHp;
                int maxMp = 100;
                int curMp = 100;

                appearBuilder.addInfo(
                        com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.GOAppear.AppearInfo.newBuilder()
                                .setObjguid(objGuid)
                                .setCamp(camp)
                                .setPos(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                                .setDir(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.Dir.newBuilder().setAngle(angle).build())
                                .setHp(curHp)
                                .setMp(curMp)
                                .setObjType(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.ObjType.ObjType_Hero)
                                .setObjTypeId(heroTypeId)
                                .build()
                );

                hpBuilder.addHpinfo(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.NotifyHPInfo.HPInfo.newBuilder()
                        .setGuid(objGuid)
                        .setCurhp(curHp)
                        .setMaxhp(maxHp)
                        .build());

                mpBuilder.addMpinfo(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.NotifyMPInfo.MPInfo.newBuilder()
                        .setGuid(objGuid)
                        .setCurmp(curMp)
                        .setMaxmp(maxMp)
                        .build());

                heroInfos.add(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.NotifyHeroInfo.newBuilder()
                        .setMsgid(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroInfo)
                        .setGuid(objGuid)
                        .setLevel(1)
                        .setExp(0)
                        .setFury(0)
                        .setAbsorb1(0)
                        .setAbsorb2(0)
                        .build());

                // 将 hero 的运行时数据同步回 battle 用户信息（供胜负判定/统计使用）
                u.setMaxHealth(maxHp);
                u.setCurrentHealth(curHp);
                if (u.getAttack() == null) {
                    u.setAttack(100);
                }
                if (u.getDefense() == null) {
                    u.setDefense(20);
                }
                if (u.getSpeed() == null) {
                    u.setSpeed(100);
                }

                // 绑定玩家对应的英雄 objguid（供后续 move/skill/tick 使用）
                if (session != null) {
                    session.bindPlayerHeroObjGuid(playerGuid, objGuid);
                    session.initHeroRuntime(objGuid, camp, heroTypeId, x, z, angle);

                    // 创建战斗世界里的 Hero 对象（正式开打后逻辑基于 GameUnit/伤害计算）
                    com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp campEnum =
                            (teamId == 2)
                                    ? com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp.TEAM_2
                                    : com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp.TEAM_1;

                    com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero heroUnit =
                            new com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero(
                                    objGuid,
                                    playerGuid,
                                    heroTypeId,
                                    "Hero_" + heroTypeId,
                                    u.getNickname() != null ? u.getNickname() : ("Player_" + playerGuid),
                                    campEnum,
                                    maxHp,
                                    maxMp
                            );
                    heroUnit.setPosX(x);
                    heroUnit.setPosY(0);
                    heroUnit.setPosZ(z);
                    heroUnit.setAttack(u.getAttack() != null ? u.getAttack() : 100);
                    heroUnit.setDefense(u.getDefense() != null ? u.getDefense() : 20);
                    heroUnit.setSpeed(u.getSpeed() != null ? u.getSpeed() : 100);

                    session.registerUnit(heroUnit);
                }
            }

            broadcastToBattle(battle, appearBuilder.build(),
                    com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE);
            broadcastToBattle(battle, hpBuilder.build(),
                    com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyHPInfo_VALUE);
            broadcastToBattle(battle, mpBuilder.build(),
                    com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyMPInfo_VALUE);

            for (var hi : heroInfos) {
                broadcastToBattle(battle, hi,
                        com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroInfo_VALUE);
            }

            log.info("[BATTLE_BOOTSTRAP] done: battleId={}, reason={}, heroes={}, players={} ",
                    battleId, reason, idx, battle.getBattleUsers() != null ? battle.getBattleUsers().size() : 0);

        } catch (Exception e) {
            log.error("[BATTLE_BOOTSTRAP] failed: battleId={} reason={} ", battle.getBattleId(), reason, e);
        }
    }

    private long calcHeroObjGuid(long battleId, int idx) {
        // 使用 battleId 作为高位前缀，确保跨 battle 不冲突。
        return (battleId << 32) | ((idx + 1) & 0xffffffffL);
    }

    private int calcSpawnX(int teamId, int slot) {
        // 先用接近原点的一组出生点，便于 robot-client 的 MoveTar(-5..5) 在可见范围内验证同步。
        int s = Math.max(0, slot);
        return (teamId == 2) ? (20 - s * 2) : (-20 + s * 2);
    }

    private int calcSpawnZ(int teamId, int slot) {
        return 0;
    }

    private int calcSpawnAngle(int teamId) {
        return (teamId == 2) ? 180 : 0;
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
            enterInProgress(battle, now, "loadComplete");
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

    /**
     * 正式开打后：广播 HPChange（对应 C++ SSGUParameterMgr::SynHP）。
     */
    public void broadcastHpChange(BattleInfo battle, long objGuid, int hp, com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason reason) {
        if (battle == null || objGuid <= 0) {
            return;
        }
        var msg = com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPChange.newBuilder()
                .setMsgid(com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyHPChange)
                .setGuid(objGuid)
                .setHp(hp)
                .setReason(reason != null ? reason : com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.HPMPChangeReason.NormalHurt)
                .build();

        broadcastToBattle(battle, msg,
                com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyHPChange_VALUE);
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

        // 对齐 C++：回推只依赖 guid -> (gsid,gcnid) + GateServerManager(gsid->channel)
        java.util.Map<Integer, java.util.List<com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS.OrderPostToGC.UserNetInfo>> byGsid = new java.util.HashMap<>();
        int missingNetInfo = 0;

        for (BattleUserInfo u : battle.getBattleUsers()) {
            if (u == null || u.getUserId() == null) continue;
            long guid = u.getUserId();

            var netInfo = enhancedBattleSessionManager.getUserNetInfo(guid);
            if (netInfo == null || !netInfo.isValid()) {
                missingNetInfo++;
                continue;
            }

            int gateServerId = netInfo.getGateServerId();
            int gameClientNetId = netInfo.getGameClientNetId();

            byGsid.computeIfAbsent(gateServerId, k -> new java.util.ArrayList<>()).add(
                    com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                            .setGsid(gateServerId)
                            .setGcnid(gameClientNetId)
                            .build()
            );
        }

        int sentGsCount = 0;
        int sentGsUsers = 0;

        for (var entry : byGsid.entrySet()) {
            int gsid = entry.getKey();
            var users = entry.getValue();
            if (users == null || users.isEmpty()) continue;

            var gsInfo = gateServerManager.getGateServer(gsid);
            if (gsInfo == null || gsInfo.getChannel() == null || !gsInfo.getChannel().isActive()) {
                continue;
            }

            var order = com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS.OrderPostToGC.newBuilder()
                    .setMsgid(com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC)
                    .addAllUsernetinfo(users)
                    .setOthermsgid(otherMsgId)
                    .setOthermsg(msgStr)
                    .build();

            gateServerManager.sendToGateServer(gsInfo.getChannel(),
                    com.gzc.just.play.last.war.protobuf.ss.sstogs.SSToGS.MsgID.eMsgToGSFromSS_OrderPostToGC_VALUE,
                    order.toByteArray());
            sentGsCount++;
            sentGsUsers += users.size();
        }

        if (otherMsgId == com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyTryToChooseHero_VALUE
                || otherMsgId == com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleHeroInfo_VALUE
                || otherMsgId == com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleStateChange_VALUE) {
            log.info("[BATTLE_FLOW] broadcastToBattle: battleId={}, otherMsgId={}, usersTotal={}, gsTargets={}, gsUsers={}, missingNetInfo={}",
                    battle.getBattleId(), otherMsgId, battle.getBattleUsers().size(), sentGsCount, sentGsUsers, missingNetInfo);
        }
    }


}