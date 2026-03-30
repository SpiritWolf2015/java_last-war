package com.gzc.just.play.last.war.sceneserver.battle.handler;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;


import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;


import com.gzc.just.play.last.war.sceneserver.battle.world.HeroRuntime;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;


import com.gzc.just.play.last.war.sceneserver.move.astar.AStarPathFinder;


import com.gzc.just.play.last.war.sceneserver.move.astar.AStarPathResult;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.move.astar.WorldPoint;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;


/**
 * 战斗消息处理器
 * 处理来自客户端和其他服务器的战斗相关消息
 * 对应 C++ SSBattleMgr 中的核心逻辑（进入战斗、移动方向等）。
 */
@Component("virtualThreadBattleMessageHandler")
public class VirtualThreadBattleMessageHandler {

    private static final Logger log = LoggerFactory.getLogger(VirtualThreadBattleMessageHandler.class);

    private static final int ERR_OK = 0;
    private static final int ERR_PARSE = 1;
    private static final int ERR_INVALID_BATTLE = 2;
    private static final int ERR_JOIN_FAILED = 3;
    private static final int ERR_NOT_IN_BATTLE = 4;
    private static final int ERR_INVALID_DIR = 5;

    private static final double EPS = 1e-6;
    private static final double DEFAULT_MOVE_SPEED = 6.0; // m/s，粗略值

    // ==================== A* 寻路基础设施（对齐 C++ SSAStar） ====================

    private static final AStarPathFinder A_STAR = new AStarPathFinder();

    private static final AStarPathFinder.Options A_STAR_OPTIONS = createAStarOptions();

    /** 当前 Java 侧尚无单位碰撞半径数据，这里先用常量近似。 */
    private static final double DEFAULT_UNIT_RADIUS = 0.40;

    /** 对齐 C++ FindDynamicBlock 的“远距离不计入动态阻挡”策略。 */
    private static final double DYNAMIC_BLOCK_NEAR_RANGE = 500.0;

    /**
     * MoveTar 路径缓存：仅在“无动态阻挡”的情况下复用路径（对齐 C++ `GetPathByCache/SavePathToCache` 思路）。
     * <p>
     * key 使用 (sx,sy,tx,ty,ifToTarget) 打包；按每张 {@link GridNavMap} 单独做一个 LRU。
     */
    private static final ConcurrentHashMap<GridNavMap, LruPathCache> PATH_CACHES = new ConcurrentHashMap<>();
    private static final int PATH_CACHE_MAX_ENTRIES_PER_MAP = 2048;

    private static AStarPathFinder.Options createAStarOptions() {
        AStarPathFinder.Options opt = new AStarPathFinder.Options();
        // 保护阈值：避免极端情况下卡住 battle 线程。
        opt.maxExpandedNodes = 3000;
        // 对齐 C++ c_maxLength 思路：open 表不宜无限增长。
        opt.maxOpenSize = 200;
        // C++ 里 pathLength/open 容量都偏小，这里给稍大一点，失败会自动回退为直线移动。
        opt.maxPathLength = 120;
        opt.nearTargetManhattanDist = 2;
        return opt;
    }

    /** 记录玩家最近一次移动方向与时间，用于模拟 C++ AskMoveDir 的持续移动意图 */
    private final Map<Long, MoveState> moveStates = new ConcurrentHashMap<>();

    /**
     * 输入被拒绝后的状态回显节流（避免同一对象在高频按键下重复刷 Free/Using 等状态消息）。
     */
    private static final long MOVE_REJECT_STATE_SYNC_INTERVAL_MS = 100;
    private final Map<String, Long> moveRejectStateSyncAt = new ConcurrentHashMap<>();


    @Autowired
    private BattleService battleService;

    @Autowired
    private com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager enhancedBattleSessionManager;

    /**
     * 处理玩家进入战斗请求（GCToSS.AskEnterBattle）
     * C++ 对应：CSSBattleMgr::OnMsgFromGC_AskEnterBattle -> CSSBattle::PostMsgToGC_EnterBattleState
     */
    public EnterBattleResult handleAskEnterBattle(Long userId,
                                                  Long battleId,
                                                  String nickname,
                                                  Long characterId,
                                                  Long clientTimeMillis) {
        EnterBattleResult result = new EnterBattleResult();
        result.setErrorCode(ERR_OK);

        if (battleId == null || battleId <= 0) {
            result.setErrorCode(ERR_INVALID_BATTLE);
            return result;
        }

        BattleInfo battle = battleService.getBattleInfo(battleId);
        if (battle == null) {
            // 兜底：如果未收到 CreateBattle，尝试创建占位战斗，避免状态机卡死
            battle = battleService.ensureBattleForEnter(battleId, userId);
        }
        if (battle == null) {
            result.setErrorCode(ERR_INVALID_BATTLE);
            return result;
        }

        // 修正：如果战斗处于 WAITING 状态，自动切换到 SELECTING_HERO 阶段，
        // 否则后续的 TrySelectHero 请求会被拒绝导致机器人超时。
        if (battle.getStatus() == BattleInfo.BattleStatus.WAITING) {
            long now = System.currentTimeMillis();
            battle.setStatus(BattleInfo.BattleStatus.SELECTING_HERO);
            battle.setStateStartTime(now);
            battle.setSelectHeroDeadline(now + BattleService.SELECT_HERO_DURATION_MS);
            // SelectRune 阶段尚未开始，deadline 先置 0；进入 SELECTING_RUNE 时再写入。
            battle.setSelectRuneDeadline(0L);

            log.info("Auto-switch battle {} status from WAITING to SELECTING_HERO on player enter", battleId);
        }


        // 尝试获取/创建玩家战斗信息
        BattleUserInfo userInfo = battleService.getPlayerBattleStats(userId);
        if (userInfo == null) {
            boolean joined = battleService.joinBattle(battleId, userId, nickname, characterId);
            if (!joined) {
                result.setErrorCode(ERR_JOIN_FAILED);
                return result;
            }
            userInfo = battleService.getPlayerBattleStats(userId);
        }

        if (userInfo == null) {
            result.setErrorCode(ERR_JOIN_FAILED);
            return result;
        }

        // 更新用户基础信息（昵称/角色）
        if (nickname != null) {
            userInfo.setNickname(nickname);
        }
        if (characterId != null) {
            userInfo.setCharacterId(characterId);
        }

        // 处理重连标记，参考 C++ m_asBattleUserInfo[pos-1].bIfReconnect
        boolean isReconnect = Boolean.TRUE.equals(userInfo.getOffline());
        userInfo.setOffline(false);
        userInfo.setReconnected(isReconnect);
        userInfo.setOfflineTime(null);
        result.setReconnect(isReconnect);

        // 计算时差（服务器 UTC 毫秒 - 客户端），保持与 C++ HeroList.timeDiff 语义一致
        long serverTime = System.currentTimeMillis();
        long timeDiff = clientTimeMillis != null ? serverTime - clientTimeMillis : 0L;
        if (timeDiff < 0) {
            timeDiff = 0;
        }

        // 组装 HeroList：使用战斗中的所有玩家 HeroTypeId 占位
        GSToGC.HeroList.Builder heroListBuilder = GSToGC.HeroList.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroList)
            .setTimeDiff(timeDiff);

        int pos = 0;
        for (BattleUserInfo u : battle.getBattleUsers().values()) {
            int heroId = u.getCharacterTypeId() == null ? 0 : u.getCharacterTypeId();
            heroListBuilder.addHeroid(heroId);
            pos++;
        }
        result.setHeroList(heroListBuilder.build());

        // 组装 BattleStateChange：用 BattleInfo.Status 映射 C++ 状态值
        GSToGC.BattleStateChange.Builder stateBuilder = GSToGC.BattleStateChange.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleStateChange)
            .setState(mapBattleState(battle.getStatus()))
            .setStatetimeleft(estimateStateTimeLeft(battle));
        result.setBattleStateChange(stateBuilder.build());

        if (isReconnect) {
            result.setReconnectInfo(buildReconnectInfo(battle, userInfo));
            var session = enhancedBattleSessionManager.getBattleSession(battleId);
            if (session != null) {
                session.sendReconnectHeroPrivateSnapshots(userId);
            }
        }



        result.setErrorCode(ERR_OK);
        return result;
    }


    /**
     * 处理玩家移动方向（GCToSS.AskMoveDir）
     * C++ 对应：CSSBattleMgr::OnMsgFromGC_AskMoveDir -> CSSAI_Hero::AskMoveDir
     */
    public MoveDirResult handlePlayerMove(Long userId, Double dirX, Double dirZ) {
        MoveDirResult result = new MoveDirResult();
        result.setErrorCode(ERR_OK);

        if (userId == null || userId <= 0) {
            result.setErrorCode(ERR_NOT_IN_BATTLE);
            return result;
        }

        if (dirX == null || dirZ == null || (Math.abs(dirX) < EPS && Math.abs(dirZ) < EPS)) {
            result.setErrorCode(ERR_INVALID_DIR);
            return result;
        }

        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null) {
            result.setErrorCode(ERR_NOT_IN_BATTLE);
            return result;
        }

        BattleUserInfo userInfo = battleService.getPlayerBattleStats(userId);
        if (userInfo == null) {
            result.setErrorCode(ERR_NOT_IN_BATTLE);
            return result;
        }

        double len = Math.sqrt(dirX * dirX + dirZ * dirZ);
        double nx = dirX / len;
        double nz = dirZ / len;

        result.setErrorCode(ERR_OK);
        result.setNormalizedDirX(nx);
        result.setNormalizedDirZ(nz);
        result.setSpeed(DEFAULT_MOVE_SPEED);

        // 强 A 形态：消息处理层只做解析与投递，写操作统一收口到 battle command。
        if (battle.getBattleId() > 0) {
            var session = enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
            if (session != null) {
                final long uid = userId;
                final double fNx = nx;
                final double fNz = nz;

                session.submitCommand(s -> {
                    // 记录玩家为在线、可控状态
                    userInfo.setOffline(false);
                    userInfo.setReconnected(false);

                    // 若已进入 battle session 世界，驱动单位持续移动（由 BattleSession tick 推进）
                    Long heroObjGuid = s.getPlayerHeroObjGuid(uid);
                    if (heroObjGuid != null && heroObjGuid > 0) {
                        var unit = s.getUnit(heroObjGuid);
                        if (unit != null) {
                            // 对齐 C++：被控/眩晕/定身时不记录持续移动意图，避免控制结束后“自动续走”。
                            if (unit.isUnderControl() || unit.isStunned() || unit.isRooted()) {
                                moveStates.remove(uid);
                                unit.stopMove(false);
                                syncRejectedMoveStateIfNeeded(s, uid, heroObjGuid, unit);
                                return;
                            }

                            // 对齐 C++ `StopAllSkill + IfMasterMoveAble`：
                            // 若 running 技能不允许移动，则尝试取消；取消失败则拒绝本次移动。
                            var sm = s.getSkillManager(heroObjGuid);
                            if (sm != null && !sm.tryPrepareForMove()) {
                                // 对齐 C++：USING 且不可停时，本次移动输入被拒绝，并立即清理本地持续移动状态。
                                moveStates.remove(uid);
                                unit.stopMove(false);
                                syncRejectedMoveStateIfNeeded(s, uid, heroObjGuid, unit);
                                return;
                            }


                        }

                    }

                    MoveState state = moveStates.computeIfAbsent(uid, k -> new MoveState());
                    state.setDirX(fNx);
                    state.setDirZ(fNz);
                    state.setSpeed(DEFAULT_MOVE_SPEED);
                    state.setLastUpdateMillis(System.currentTimeMillis());

                    if (heroObjGuid != null && heroObjGuid > 0) {
                        var unit = s.getUnit(heroObjGuid);
                        if (unit != null) {
                            unit.startMove(new com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3((float) fNx, 0f, (float) fNz), DEFAULT_MOVE_SPEED);
                        }
                    }
                });

            } else {
                // battle session 尚未就绪：只记录输入（后续可在入场后由 AI/客户端继续驱动）。
                MoveState state = moveStates.computeIfAbsent(userId, k -> new MoveState());
                state.setDirX(nx);
                state.setDirZ(nz);
                state.setSpeed(DEFAULT_MOVE_SPEED);
                state.setLastUpdateMillis(System.currentTimeMillis());

                userInfo.setOffline(false);
                userInfo.setReconnected(false);
            }
        }

        return result;
    }

    public void handleSelectCharacter(Long userId, Long characterId, Integer heroTypeId) {
        if (userId == null || userId <= 0) {
            return;
        }
        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return;
        }
        var session = enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
        if (session == null) {
            return;
        }

        final long uid = userId;
        final Long cid = characterId;
        final Integer hid = heroTypeId;

        // 强 A 形态：只投递 command。
        session.submitCommand(s -> {
            try {
                BattleUserInfo userInfo = battleService.getPlayerBattleStats(uid);
                if (userInfo != null) {
                    userInfo.setCharacterId(cid);
                    userInfo.setCharacterTypeId(hid);
                    userInfo.setHeroChoosed(true);
                }
            } catch (Exception e) {
                log.error("处理选择角色异常", e);
            }
        });
    }

    public void handleTrySelectHero(Long userId, Integer heroId) {
        if (userId == null || userId <= 0) {
            return;
        }
        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return;
        }
        var session = enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
        if (session == null) {
            return;
        }

        final long uid = userId;
        final int hid = (heroId != null) ? heroId : 0;

        // 强 A 形态：只投递 command。
        session.submitCommand(s -> {
            try {
                boolean success = battleService.trySelectHero(uid, hid);
                if (!success) {
                    log.warn("handleTrySelectHero: battleService.trySelectHero returned false for userId={} heroId={}", uid, hid);
                }
            } catch (Exception e) {
                log.error("处理尝试选择英雄异常", e);
            }
        });
    }

    public void handleSelectHero(Long userId, Integer heroId) {
        if (userId == null || userId <= 0) {
            return;
        }
        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return;
        }
        var session = enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
        if (session == null) {
            return;
        }

        final long uid = userId;
        final int hid = (heroId != null) ? heroId : 0;

        // 强 A 形态：只投递 command。
        session.submitCommand(s -> {
            try {
                boolean success = battleService.selectHero(uid, hid);
                if (!success) {
                    // 常见原因：迟到包（状态已 LOADING）/重复选择/非法 heroId，避免刷 WARN
                    if (log.isDebugEnabled()) {
                        log.debug("handleSelectHero rejected: userId={} heroId={}", uid, hid);
                    }
                }
            } catch (Exception e) {
                log.error("处理锁定英雄异常", e);
            }
        });
    }

    public void handleSelectRunePage(Long userId, Integer runePageIndex) {
        if (userId == null || userId <= 0) {
            return;
        }
        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return;
        }
        var session = enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
        if (session == null) {
            return;
        }

        final long uid = userId;
        final int page = (runePageIndex != null) ? runePageIndex : 0;

        // 强 A 形态：只投递 command。
        session.submitCommand(s -> {
            try {
                battleService.selectRunePage(uid, page);
            } catch (Exception e) {
                log.error("处理选择符文页异常", e);
            }
        });
    }


    public void handleLoadBattleComplete(Long userId) {
        if (userId == null || userId <= 0) {
            return;
        }
        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return;
        }
        var session = enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
        if (session == null) {
            return;
        }

        final long uid = userId;

        // 强 A 形态：只投递 command。
        session.submitCommand(s -> {
            try {
                BattleUserInfo userInfo = battleService.getPlayerBattleStats(uid);
                boolean shouldReplayReconnectWorld = userInfo != null && userInfo.getReconnected();

                battleService.markPlayerLoadComplete(uid);

                BattleInfo currentBattle = battleService.getUserBattle(uid);
                boolean battleAlreadyPlaying = s.getBattleState() == BattleState.IN_PROGRESS
                        || (currentBattle != null && currentBattle.getStatus() == BattleInfo.BattleStatus.IN_PROGRESS);
                if (shouldReplayReconnectWorld && battleAlreadyPlaying) {
                    s.sendReconnectWorldSnapshots(uid);
                    if (userInfo != null) {
                        userInfo.setReconnected(false);
                    }
                }

            } catch (Exception e) {
                log.error("处理加载完成异常", e);
            }
        });
    }


    /**
     * 祭坛业务触发入口：对齐 C++ `ReportAltarStrawSolder -> ReportStrawSolder/StrawSolder`。
     */
    public void handleReportAltarStrawSolder(Long userId, GCToSS.ReportAltarStrawSolder msg) {
        if (userId == null || userId <= 0 || msg == null || !msg.hasIndex() || !msg.hasType()) {
            return;
        }

        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return;
        }

        var session = enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
        if (session == null) {
            return;
        }

        final long uid = userId;
        final int altarId = msg.getIndex();
        final int objType = msg.getType();
        session.submitCommand(s -> s.reportAltarStrawSolder(uid, altarId, objType));
    }

    /**
     * Guide 步骤消息：驱动战场事件规则状态切换（对齐 C++ OnMsgFromGC_AskSSGuideStepComp -> CheckBornSolderOrHero）。
     * <p>
     * 当前收口“可受击规则”分支：

     * - ebornhero：开启玩家英雄无敌（对应 C++ 出生 AI 英雄后的阶段保护）；
     * - ebornsolder：按 `mapId + stepId` 启用可配置出兵（对齐 C++ `AddGuideNpc`）；
     * - nextstep/ecomptask：关闭玩家英雄无敌，并按 stepId 触发 closeborn 关停出兵（对齐 C++ `CheckStopBornSolder`）；
     * - ecomptask：按 stepId + mapId 命中配置，放开对应建筑类型受击（含 objType/atkType 约束）。



     */
    public void handleGuideStepComp(Long userId, GCToSS.AskSSGuideStepComp msg) {
        if (userId == null || userId <= 0 || msg == null) {
            return;
        }

        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return;
        }

        var session = enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
        if (session == null) {
            return;
        }

        final long uid = userId;
        session.submitCommand(s -> s.handleGuideStepComp(uid, msg));

    }

    /**
     * AskBuyGoods：对齐 C++ 购买长尾语义，统一收口补差价、免费上合成、唯一限制与 GoodsInfo 同步。
     */
    public void handleBuyGoods(Long userId, Integer typeId) {
        if (userId == null || userId <= 0 || typeId == null || typeId <= 0) {
            return;
        }

        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return;
        }
        var session = enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
        if (session == null) {
            return;
        }

        final long uid = userId;
        final int itemTypeId = typeId;
        session.submitCommand(s -> {
            Long heroObjGuid = s.getPlayerHeroObjGuid(uid);
            if (heroObjGuid == null || heroObjGuid <= 0) {
                return;
            }

            GameUnit unit = s.getUnit(heroObjGuid);
            if (!(unit instanceof Hero hero)) {
                return;
            }

            UnitConfigManager cfgMgr = UnitConfigManager.getInstance();
            UnitConfigManager.GoodsBuyPlan buyPlan = cfgMgr.buildGoodsBuyPlan(hero, itemTypeId);
            if (buyPlan == null || buyPlan.originalGoods == null || buyPlan.finalGoods == null) {
                return;
            }
            if (hero.isDead() && !buyPlan.originalGoods.canBuyWhenDead) {
                return;
            }

            Set<Integer> consumeSlots = new HashSet<>(buyPlan.consumeSlots);
            if (hasGoodsUniqueConflict(hero, buyPlan.finalGoods, consumeSlots)) {
                return;
            }

            int insertSlot = resolveBuyGoodsInsertSlot(hero, buyPlan.finalGoods, consumeSlots);
            if (insertSlot < 0) {
                return;
            }

            int cost = Math.max(0, buyPlan.consumeCp);
            UnitConfigManager.GoodsCostType costType = UnitConfigManager.GoodsCostType.fromCode(buyPlan.cpCostType);
            if (!consumeBuyGoodsCp(hero, costType, cost)) {
                return;
            }

            for (Integer slot : buyPlan.consumeSlots) {
                if (slot != null) {
                    decreaseGoodsInSlot(s, hero, slot, GoodsDecreaseReason.COMPOSE);
                }
            }

            insertBoughtGoods(s, hero, insertSlot, buyPlan.finalGoods, buyPlan.composed);


            if (buyPlan.finalGoods.usedAfterBuyed) {
                boolean used = tryAutoUseBoughtGoods(s, hero, buyPlan.finalGoods);
                if (used && buyPlan.finalGoods.usedDestroy) {
                    decreaseGoodsInSlot(s, hero, insertSlot, GoodsDecreaseReason.USE);

                }
            }

            if (cost > 0) {
                s.notifyCurCp(heroObjGuid, hero.getPersonalCp(), hero.getTeamCp());
            }
            s.notifyGoodsInfoChanged(heroObjGuid);
            s.notifyHeroInfoChanged(heroObjGuid);
        });

    }


    /**
     * AskUseGoods：按物品槽位取技能并复用技能释放链路（与 AskUseSkill 共用校验/冷却/状态语义）。
     */
    public void handleUseGoods(Long userId, Integer goodsPos) {
        if (userId == null || userId <= 0 || goodsPos == null || goodsPos < 0) {
            return;
        }

        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return;
        }
        var session = enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
        if (session == null) {
            return;
        }

        final long uid = userId;
        final int pos = goodsPos;

        session.submitCommand(s -> {
            Long heroObjGuid = s.getPlayerHeroObjGuid(uid);
            if (heroObjGuid == null || heroObjGuid <= 0) {
                return;
            }
            GameUnit u = s.getUnit(heroObjGuid);
            if (!(u instanceof Hero hero) || hero.isDead()) {
                return;
            }
            if (pos >= hero.getGoodsSlotSize()) {
                return;
            }

            int skillId = hero.getGoodsSkillIdAt(pos);
            if (skillId <= 0 || !hero.hasGoodsAt(pos) || hero.isGoodsInvalidButNotDestroyAt(pos)) {
                return;
            }

            decreaseGoodsInSlot(s, hero, pos, GoodsDecreaseReason.USE);

            s.notifyGoodsInfoChanged(heroObjGuid);
            s.notifyHeroInfoChanged(heroObjGuid);

            // 关键修正：在 battle command 执行点直接衔接技能释放链路，避免外层异步竞态导致丢释放。
            handlePlayerAttack(uid, 0L, skillId);

        });
    }

    /**
     * AskSellGoods：对齐 C++ `AskSelGoods`，卖出单个物品并返还一半 CP。
     */
    public void handleSellGoods(Long userId, Integer goodsPos) {
        if (userId == null || userId <= 0 || goodsPos == null || goodsPos < 0) {
            return;
        }

        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return;
        }
        var session = enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
        if (session == null) {
            return;
        }

        final long uid = userId;
        final int pos = goodsPos;
        session.submitCommand(s -> {
            Long heroObjGuid = s.getPlayerHeroObjGuid(uid);
            if (heroObjGuid == null || heroObjGuid <= 0) {
                return;
            }
            GameUnit unit = s.getUnit(heroObjGuid);
            if (!(unit instanceof Hero hero)) {
                return;
            }
            if (pos >= hero.getGoodsSlotSize()) {
                return;
            }

            int goodsTypeId = hero.getGoodsTypeIdAt(pos);
            int goodsCount = hero.getGoodsCountAt(pos);
            if (goodsTypeId <= 0 || goodsCount <= 0) {

                return;
            }

            UnitConfigManager.GoodsBuyConfig goodsCfg = UnitConfigManager.getInstance().getGoodsBuyConfig(goodsTypeId);
            if (goodsCfg == null) {
                return;
            }
            if (hero.isDead() && !goodsCfg.canBuyWhenDead) {
                return;
            }

            int refundCp = Math.max(0, goodsCfg.cpCost) / 2;
            UnitConfigManager.GoodsCostType costType = UnitConfigManager.GoodsCostType.fromCode(goodsCfg.cpCostType);
            if (refundCp > 0 && !grantGoodsCp(hero, costType, refundCp)) {
                return;
            }

            decreaseGoodsInSlot(s, hero, pos, GoodsDecreaseReason.SELL);

            if (refundCp > 0) {
                s.notifyCurCp(heroObjGuid, hero.getPersonalCp(), hero.getTeamCp());
            }
            s.notifyGoodsInfoChanged(heroObjGuid);
            s.notifyHeroInfoChanged(heroObjGuid);
        });
    }

    /**
     * AskMoveGoods：对齐 C++ `AskMoveGoods`，交换两个槽位并同步物品快照。
     */
    public void handleMoveGoods(Long userId, Integer fromPos, Integer toPos) {
        if (userId == null || userId <= 0 || fromPos == null || fromPos < 0 || toPos == null || toPos < 0) {
            return;
        }

        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return;
        }
        var session = enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
        if (session == null) {
            return;
        }

        final long uid = userId;
        final int from = fromPos;
        final int to = toPos;
        session.submitCommand(s -> {
            Long heroObjGuid = s.getPlayerHeroObjGuid(uid);
            if (heroObjGuid == null || heroObjGuid <= 0) {
                return;
            }
            GameUnit unit = s.getUnit(heroObjGuid);
            if (!(unit instanceof Hero hero)) {
                return;
            }
            if (from >= hero.getGoodsSlotSize() || to >= hero.getGoodsSlotSize() || from == to) {
                return;
            }
            if (!hero.hasGoodsAt(from)) {
                return;
            }


            hero.swapGoodsSlots(from, to);
            s.notifyGoodsInfoChanged(heroObjGuid);
        });
    }

    private enum GoodsDecreaseReason {
        USE,
        SELL,
        COMPOSE
    }

    private boolean consumeBuyGoodsCp(Hero hero, UnitConfigManager.GoodsCostType costType, int cost) {


        if (hero == null || cost < 0) {
            return false;
        }
        if (cost == 0) {
            return costType != UnitConfigManager.GoodsCostType.INVALID;
        }

        return switch (costType) {
            case PERSONAL -> hero.getPersonalCp() >= cost && hero.changePersonalCp(-cost);
            case TEAM -> hero.getTeamCp() >= cost && hero.changeTeamCp(-cost);
            default -> false;
        };
    }

    private boolean grantGoodsCp(Hero hero, UnitConfigManager.GoodsCostType costType, int amount) {
        if (hero == null || amount < 0) {
            return false;
        }
        if (amount == 0) {
            return true;
        }

        return switch (costType) {
            case PERSONAL -> hero.changePersonalCp(amount);
            case TEAM -> hero.changeTeamCp(amount);
            default -> false;
        };
    }


    private boolean hasGoodsUniqueConflict(Hero hero,
                                           UnitConfigManager.GoodsBuyConfig finalGoods,
                                           Set<Integer> consumeSlots) {
        if (hero == null || finalGoods == null) {
            return true;
        }

        for (int i = 0; i < hero.getGoodsSlotSize(); i++) {
            int projectedCount = getProjectedGoodsCount(hero, i, consumeSlots);
            if (projectedCount <= 0) {
                continue;
            }

            int projectedTypeId = hero.getGoodsTypeIdAt(i);

            if (finalGoods.uniqueId && projectedTypeId == finalGoods.goodsTypeId) {
                return true;
            }

            if (finalGoods.uniqueTypeId <= 0) {
                continue;
            }

            UnitConfigManager.GoodsBuyConfig ownedCfg = UnitConfigManager.getInstance().getGoodsBuyConfig(projectedTypeId);
            if (ownedCfg != null && ownedCfg.uniqueTypeId == finalGoods.uniqueTypeId) {
                return true;
            }
        }
        return false;
    }

    private int resolveBuyGoodsInsertSlot(Hero hero,
                                          UnitConfigManager.GoodsBuyConfig finalGoods,
                                          Set<Integer> consumeSlots) {
        if (hero == null || finalGoods == null) {
            return -1;
        }

        int finalSpecialFlag = resolveGoodsSpecialFlag(finalGoods);
        int maxOverlap = Math.max(1, finalGoods.overlapTimes);
        for (int i = 0; i < hero.getGoodsSlotSize(); i++) {
            int projectedCount = getProjectedGoodsCount(hero, i, consumeSlots);
            if (projectedCount <= 0) {
                continue;
            }
            if (hero.getGoodsTypeIdAt(i) == finalGoods.goodsTypeId
                    && hero.getGoodsSpecialFlagAt(i) == Hero.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL
                    && finalSpecialFlag == Hero.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL
                    && projectedCount < maxOverlap) {

                return i;
            }
        }

        for (int i = 0; i < hero.getGoodsSlotSize(); i++) {
            if (getProjectedGoodsCount(hero, i, consumeSlots) <= 0) {
                return i;
            }
        }
        return -1;
    }

    private int getProjectedGoodsCount(Hero hero, int slot, Set<Integer> consumeSlots) {
        if (hero == null || slot < 0 || slot >= hero.getGoodsSlotSize()) {
            return 0;
        }
        int currentCount = hero.getGoodsCountAt(slot);
        if (consumeSlots != null && consumeSlots.contains(slot) && currentCount > 0) {
            return currentCount - 1;
        }
        return currentCount;
    }

    private int resolveGoodsSpecialFlag(UnitConfigManager.GoodsBuyConfig goodsCfg) {
        if (goodsCfg == null) {
            return Hero.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL;
        }
        if (goodsCfg.useTimes == Hero.GOODS_SPECIFICA_FLAG_INFINITE_USE) {
            return Hero.GOODS_SPECIFICA_FLAG_INFINITE_USE;
        }
        if (goodsCfg.useTimes <= 0 && !goodsCfg.usedDestroy) {
            return Hero.GOODS_SPECIFICA_FLAG_INVALID_BUT_NOT_DESTORY;
        }
        return Hero.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL;
    }

    private int resolveBoughtGoodsCount(UnitConfigManager.GoodsBuyConfig goodsCfg) {
        if (goodsCfg == null) {
            return 0;
        }
        if (goodsCfg.useTimes > 0) {
            return goodsCfg.useTimes;
        }
        return 1;
    }

    private int resolveGoodsSkillId(UnitConfigManager.GoodsBuyConfig goodsCfg) {
        if (goodsCfg == null) {
            return 0;
        }
        return Math.max(0, goodsCfg.skillId);
    }

    private void insertBoughtGoods(BattleSession session, Hero hero, int slot, UnitConfigManager.GoodsBuyConfig goodsCfg, boolean ifComposed) {

        if (hero == null || goodsCfg == null || slot < 0 || slot >= hero.getGoodsSlotSize()) {
            return;
        }

        int currentCount = hero.getGoodsCountAt(slot);
        int currentTypeId = hero.getGoodsTypeIdAt(slot);
        int currentSpecialFlag = hero.getGoodsSpecialFlagAt(slot);
        int newSpecialFlag = resolveGoodsSpecialFlag(goodsCfg);
        int newSkillId = resolveGoodsSkillId(goodsCfg);
        int maxOverlap = Math.max(1, goodsCfg.overlapTimes);
        if (currentCount > 0
                && currentTypeId == goodsCfg.goodsTypeId
                && currentSpecialFlag == Hero.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL
                && newSpecialFlag == Hero.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL) {
            hero.setGoodsSlot(
                    slot,
                    goodsCfg.goodsTypeId,
                    newSkillId,
                    Math.min(maxOverlap, currentCount + 1),
                    ifComposed,
                    Hero.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL);
            hero.resetGoodsStateAt(slot);
            applyGoodsRuntimeOnInsert(session, hero, goodsCfg);
            return;
        }
        hero.setGoodsSlot(slot,
                goodsCfg.goodsTypeId,
                newSkillId,
                resolveBoughtGoodsCount(goodsCfg),
                ifComposed,
                newSpecialFlag);
        hero.resetGoodsStateAt(slot);
        applyGoodsRuntimeOnInsert(session, hero, goodsCfg);

    }

    private void applyGoodsRuntimeOnInsert(BattleSession session, Hero hero, UnitConfigManager.GoodsBuyConfig goodsCfg) {
        applyGoodsEffects(hero, goodsCfg, true);
        mountGoodsPassiveSkills(session, hero, goodsCfg);
    }

    private void mountGoodsPassiveSkills(BattleSession session, Hero hero, UnitConfigManager.GoodsBuyConfig goodsCfg) {
        if (session == null || hero == null || goodsCfg == null || goodsCfg.passiveSkillIds == null || goodsCfg.passiveSkillIds.isEmpty()) {
            return;
        }
        for (Integer passiveSkillId : goodsCfg.passiveSkillIds) {
            if (passiveSkillId == null || passiveSkillId <= 0 || hero.getGoodsPassiveUniqueId(passiveSkillId) > 0) {
                continue;
            }
            long uniqueId = session.getPassiveSkillManager().addPassiveSkill(hero, passiveSkillId, System.currentTimeMillis());
            if (uniqueId > 0) {
                hero.bindGoodsPassiveUniqueId(passiveSkillId, uniqueId);
            }
        }
    }

    private void unmountGoodsPassiveSkills(BattleSession session, Hero hero, UnitConfigManager.GoodsBuyConfig goodsCfg) {
        if (session == null || hero == null || goodsCfg == null || goodsCfg.passiveSkillIds == null || goodsCfg.passiveSkillIds.isEmpty()) {
            return;
        }
        for (Integer passiveSkillId : goodsCfg.passiveSkillIds) {
            if (passiveSkillId == null || passiveSkillId <= 0 || hasRemainingGoodsPassive(hero, passiveSkillId)) {
                continue;
            }
            long uniqueId = hero.unbindGoodsPassiveUniqueId(passiveSkillId);
            if (uniqueId > 0) {
                session.getPassiveSkillManager().removePassiveSkill(uniqueId);
            }
        }
    }

    private boolean hasRemainingGoodsPassive(Hero hero, int passiveSkillId) {
        if (hero == null || passiveSkillId <= 0) {
            return false;
        }
        for (int i = 0; i < hero.getGoodsSlotSize(); i++) {
            if (!hero.hasGoodsAt(i)) {
                continue;
            }
            UnitConfigManager.GoodsBuyConfig slotCfg = UnitConfigManager.getInstance().getGoodsBuyConfig(hero.getGoodsTypeIdAt(i));
            if (slotCfg != null && slotCfg.passiveSkillIds != null && slotCfg.passiveSkillIds.contains(passiveSkillId)) {
                return true;
            }
        }
        return false;
    }

    private void applyGoodsEffects(Hero hero, UnitConfigManager.GoodsBuyConfig goodsCfg, boolean add) {
        if (hero == null || goodsCfg == null || goodsCfg.effects == null || goodsCfg.effects.isEmpty()) {
            return;
        }
        for (UnitConfigManager.GoodsEffectConfig effectCfg : goodsCfg.effects) {
            if (effectCfg == null || effectCfg.attrType <= 0) {
                continue;
            }
            switch (effectCfg.attrType) {
                case 5 -> hero.setPhysicalAttack(hero.getPhysicalAttack() + signedGoodsEffectDelta(effectCfg.value, add));
                case 6 -> hero.setMagicAttack(hero.getMagicAttack() + signedGoodsEffectDelta(effectCfg.value, add));
                case 7 -> hero.setPhysicalDefense(hero.getPhysicalDefense() + signedGoodsEffectDelta(effectCfg.value, add));
                case 8 -> hero.setMagicDefense(hero.getMagicDefense() + signedGoodsEffectDelta(effectCfg.value, add));
                case 9 -> hero.addMoveSpeed(signedGoodsEffectDelta(effectCfg.value, add));
                case 10 -> hero.addAttackSpeed(signedGoodsEffectDelta(effectCfg.value, add));
                case 11 -> hero.modifyAttribute(com.gzc.just.play.last.war.sceneserver.attribute.AttributeType.MAX_HEALTH,
                        signedGoodsEffectDelta(effectCfg.value, add));
                case 12 -> hero.modifyAttribute(com.gzc.just.play.last.war.sceneserver.attribute.AttributeType.MAX_MANA,
                        signedGoodsEffectDelta(effectCfg.value, add));
                case 13 -> hero.modifyAttribute(com.gzc.just.play.last.war.sceneserver.attribute.AttributeType.HEALTH_RECOVER_RATE,
                        signedGoodsEffectDelta(effectCfg.value, add));
                case 14 -> hero.modifyAttribute(com.gzc.just.play.last.war.sceneserver.attribute.AttributeType.MANA_RECOVER_RATE,
                        signedGoodsEffectDelta(effectCfg.value, add));
                case 20 -> hero.setLifeSteal(hero.getLifeStealPermilleInt() + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
                case 23 -> hero.setCritRate(hero.getCritRate() + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
                case 24 -> hero.setCritDamage(hero.getCritDamage() + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
                case 30 -> hero.setArmorPenetration(hero.getArmorPenetration() + signedGoodsEffectDelta(effectCfg.value, add));
                case 31 -> hero.setArmorPenetrationPercentPermille(
                        hero.getArmorPenetrationPercentPermille() + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
                case 32 -> hero.setMagicPenetration(hero.getMagicPenetration() + signedGoodsEffectDelta(effectCfg.value, add));
                case 33 -> hero.setMagicPenetrationPercentPermille(
                        hero.getMagicPenetrationPercentPermille() + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
                case 34 -> hero.setCooldownReducePermille(hero.getCooldownReducePermille() + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
                case 35 -> hero.setPhysicalDamageReduceRate(hero.getPhysicalDamageReduceRate() + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
                case 36 -> hero.setMagicDamageReduceRate(hero.getMagicDamageReduceRate() + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
                case 37 -> hero.setTrueDamageReduceRate(hero.getTrueDamageReduceRate() + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
                case 38 -> hero.setPhysicalDamageReduceNum(hero.getPhysicalDamageReduceNum() + signedGoodsEffectDelta(effectCfg.value, add));
                case 39 -> hero.setMagicDamageReduceNum(hero.getMagicDamageReduceNum() + signedGoodsEffectDelta(effectCfg.value, add));
                case 40 -> hero.setTrueDamageReduceNum(hero.getTrueDamageReduceNum() + signedGoodsEffectDelta(effectCfg.value, add));
                case 41 -> hero.setSpellVamp(hero.getSpellVampPermilleInt() + signedGoodsEffectDelta(resolveGoodsRateDelta(effectCfg), add));
                default -> {
                }
            }
        }
    }

    private int resolveGoodsRateDelta(UnitConfigManager.GoodsEffectConfig effectCfg) {
        if (effectCfg == null) {
            return 0;
        }
        return effectCfg.value != 0 ? effectCfg.value : effectCfg.percent;
    }

    private int signedGoodsEffectDelta(int delta, boolean add) {
        return add ? delta : -delta;
    }

    private void decreaseGoodsInSlot(BattleSession session, Hero hero, int slot, GoodsDecreaseReason reason) {
        if (hero == null || slot < 0 || slot >= hero.getGoodsSlotSize() || !hero.hasGoodsAt(slot)) {
            return;
        }

        int currentCount = hero.getGoodsCountAt(slot);
        int currentTypeId = hero.getGoodsTypeIdAt(slot);
        int currentSkillId = hero.getGoodsSkillIdAt(slot);
        int specialFlag = hero.getGoodsSpecialFlagAt(slot);
        UnitConfigManager.GoodsBuyConfig goodsCfg = UnitConfigManager.getInstance().getGoodsBuyConfig(currentTypeId);

        if (reason == GoodsDecreaseReason.USE) {
            if (specialFlag == Hero.GOODS_SPECIFICA_FLAG_INVALID_BUT_NOT_DESTORY) {
                return;
            }
            if (specialFlag == Hero.GOODS_SPECIFICA_FLAG_INFINITE_USE) {
                hero.setGoodsComposedAt(slot, false);
                hero.resetGoodsStateAt(slot);
                return;
            }
        }

        if (specialFlag != Hero.GOODS_SPECIFICA_FLAG_INFINITE_USE) {
            applyGoodsEffects(hero, goodsCfg, false);
        }

        boolean clearSlot = specialFlag != Hero.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL || currentCount <= 1;
        if (clearSlot) {
            hero.clearGoodsSlot(slot);
            unmountGoodsPassiveSkills(session, hero, goodsCfg);
            return;
        }

        hero.setGoodsSlot(slot,
                currentTypeId,
                currentSkillId,
                currentCount - 1,
                false,
                Hero.GOODS_SPECIFICA_FLAG_NO_SPECIFICAL);
        hero.resetGoodsStateAt(slot);

    }



    private boolean tryAutoUseBoughtGoods(BattleSession session,

                                          Hero hero,
                                          UnitConfigManager.GoodsBuyConfig goodsCfg) {
        if (session == null || hero == null || goodsCfg == null || goodsCfg.skillId <= 0) {
            return false;
        }

        var skillManager = session.getSkillManager(hero.getObjectId());
        return skillManager != null && skillManager.startCastSkill(
                goodsCfg.skillId,
                hero,
                (float) hero.getPosX(),
                (float) hero.getPosY(),
                (float) hero.getPosZ(),
                System.currentTimeMillis());
    }

    /**
     * AskBuyRebornHero：对齐 C++ `AskBuyReborn -> AskRebornHero`。

     * <p>
     * 当前已收口 Scene 内核心资源语义：死亡校验、剩余复活次数校验、钻石余额校验、成功后 `diamondUsed`
     * / `heroRebornTimes` / `buyRebornTimes` 扣减，以及回出生点、FullHP/MP、SyncState、NotifyHeroReborn/RebornSuccess。
     */

    public void handleBuyRebornHero(Long userId) {
        if (userId == null || userId <= 0) {
            return;
        }

        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return;
        }
        var session = enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
        if (session == null) {
            return;
        }

        final long uid = userId;
        session.submitCommand(s -> {
            Long heroObjGuid = s.getPlayerHeroObjGuid(uid);
            if (heroObjGuid == null || heroObjGuid <= 0) {
                return;
            }

            GameUnit unit = s.getUnit(heroObjGuid);
            if (!(unit instanceof Hero hero) || !hero.isDead()) {
                return;
            }

            int rebornCost = hero.getBuyRebornCost();
            if (!hero.canBuyRebornWithCost(rebornCost)) {
                return;
            }

            HeroRuntime heroRuntime = s.getHeroRuntime(heroObjGuid);
            int targetAngle = normalizeAngleDeg((int) Math.round(Math.toDegrees(hero.getDirectionAngle())));
            if (heroRuntime != null) {
                hero.setPosition(new Position(heroRuntime.getBornX(), hero.getPosY(), heroRuntime.getBornZ()));
                double radians = Math.toRadians(heroRuntime.getBornAngle());
                hero.setDirection(new Vector3(Math.cos(radians), 0.0, Math.sin(radians)));
                targetAngle = normalizeAngleDeg(heroRuntime.getBornAngle());
            }

            sendNotifyHeroReborn(uid);
            hero.revive(100);
            hero.applyBuyRebornSuccess(rebornCost);

            int posX = (int) Math.round(hero.getPosX());
            int posZ = (int) Math.round(hero.getPosZ());
            s.updateHeroPos(heroObjGuid, posX, posZ, targetAngle);
            s.notifyHeroInfoChanged(heroObjGuid);
            s.notifyHeroRebornTimes(uid, hero, 0, true);
            sendFreeStateSnapshotNow(s, heroObjGuid, hero);
            sendBuyRebornSuccess(uid, heroObjGuid);

        });
    }

    private void sendNotifyHeroReborn(long userId) {
        GSToGC.NotifyHeroReborn msg = GSToGC.NotifyHeroReborn.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroReborn)
                .build();
        enhancedBattleSessionManager.sendToUser(
                userId,
                GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroReborn_VALUE,
                msg.toByteArray());
    }

    private void sendBuyRebornSuccess(long userId, long heroObjGuid) {
        GSToGC.RebornSuccess msg = GSToGC.RebornSuccess.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBuyRebornSuccess)
                .setGuid(heroObjGuid)
                .build();
        enhancedBattleSessionManager.sendToUser(
                userId,
                GSToGC.MsgID.eMsgToGCFromGS_NotifyBuyRebornSuccess_VALUE,
                msg.toByteArray());
    }

    /**
     * AskAbsorbMonster：对齐机器人吸附链路，消费锁定野怪并写入吸附槽位。
     */

    public void handleAbsorbMonster(Long userId, Integer removeSlot) {
        if (userId == null || userId <= 0) {
            return;
        }

        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return;
        }
        var session = enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
        if (session == null) {
            return;
        }

        final long uid = userId;
        final int slot = (removeSlot != null && removeSlot >= 0) ? Math.min(removeSlot, 1) : 0;
        session.submitCommand(s -> {
            Long heroObjGuid = s.getPlayerHeroObjGuid(uid);
            if (heroObjGuid == null || heroObjGuid <= 0) {
                return;
            }

            GameUnit heroUnit = s.getUnit(heroObjGuid);
            if (!(heroUnit instanceof Hero hero) || hero.isDead()) {
                return;
            }

            Long lockedTarget = s.getLockedTarget(uid);
            if (lockedTarget == null || lockedTarget <= 0) {
                return;
            }

            GameUnit targetUnit = s.getUnit(lockedTarget);
            if (!(targetUnit instanceof NPC npc) || npc.isDead()) {
                return;
            }
            if (npc.getCamp() != GameObjectCamp.MONSTER) {
                return;
            }

            int absorbSkillId = UnitConfigManager.getInstance().getNpcAbsorbSkillId(npc.getNpcTypeId());
            if (absorbSkillId <= 0) {
                return;
            }

            int absorbCost = UnitConfigManager.getInstance().getNpcAbsorbCost(npc);
            if (absorbCost < 0 || hero.getPersonalCp() < absorbCost) {
                return;
            }
            if (absorbCost > 0 && !hero.changePersonalCp(-absorbCost)) {
                return;
            }

            hero.setAbsorbSlot(slot, npc.getNpcTypeId(), absorbSkillId);
            s.unregisterUnit(npc.getObjectId(), "ask-absorb-monster");
            if (absorbCost > 0) {
                s.notifyCurCp(heroObjGuid, hero.getPersonalCp(), hero.getTeamCp());
            }
            s.notifyHeroInfoChanged(heroObjGuid);

        });
    }

    /**
     * AskGasExplosion：最小闭环对齐 C++ 爆气入口。
     */
    public void handleGasExplosion(Long userId) {
        if (userId == null || userId <= 0) {
            return;
        }

        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return;
        }
        var session = enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
        if (session == null) {
            return;
        }

        final long uid = userId;
        session.submitCommand(s -> {
            Long heroObjGuid = s.getPlayerHeroObjGuid(uid);
            if (heroObjGuid == null || heroObjGuid <= 0) {
                return;
            }

            GameUnit heroUnit = s.getUnit(heroObjGuid);
            if (!(heroUnit instanceof Hero hero) || hero.isDead()) {
                return;
            }

            if (hero.isUnderControl() || hero.isStunned() || hero.isSilenced()) {
                return;
            }
            if (!hero.tryEnterFuryRunState()) {
                return;
            }
            s.notifyFuryStateChanged(heroObjGuid);
            s.notifyFuryValueChanged(heroObjGuid);
            s.notifyHeroInfoChanged(heroObjGuid);


        });
    }

    /**
     * 正式开打后：处理玩家攻击/用技能。



     *
     * 现阶段实现目标：
     * - 支持 LockTar 锁定目标 + UseSkill 触发一次伤害
     * - 广播 HPChange（robot-client 已有 handler，可观测）
     */
    public void handlePlayerAttack(Long userId, Long targetIdIgnored, Integer skillId) {
        if (userId == null || userId <= 0) {
            return;
        }

        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return;
        }
        if (battle.getStatus() != BattleInfo.BattleStatus.IN_PROGRESS) {
            return;
        }

        var session = enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
        if (session == null) {
            return;
        }

        final long uid = userId;
        final int sid = (skillId != null) ? skillId : 0;

        // 强 A 形态：这里只投递 command，真正的伤害/技能/统计写入统一在 command 执行阶段完成。
        session.submitCommand(s -> {
            BattleInfo curBattle = battleService.getUserBattle(uid);
            if (curBattle == null || curBattle.getBattleId() != s.getBattleId()) {
                return;
            }
            if (curBattle.getStatus() != BattleInfo.BattleStatus.IN_PROGRESS) {
                return;
            }

            Long attackerObjGuid = s.getPlayerHeroObjGuid(uid);
            if (attackerObjGuid == null || attackerObjGuid <= 0) {
                return;
            }

            var attacker = s.getUnit(attackerObjGuid);
            if (attacker == null || attacker.isDead()) {
                return;
            }

            // 对齐 C++：被控/眩晕时不能发起攻击。
            if (attacker.isUnderControl() || attacker.isStunned()) {
                return;
            }


            long targetObjGuid = resolveAttackTargetObjGuid(s, attacker, uid);
            if (targetObjGuid <= 0) {
                return;
            }

            var target = s.getUnit(targetObjGuid);
            if (target == null || target.isDead()) {
                return;
            }

            // 防止友伤（最小规则：不同阵营才可攻击）
            if (!com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp.isEnemy(attacker.getCamp(), target.getCamp())) {
                return;
            }

            int beforeHp = target.getCurrentHealth();

            boolean handledBySkillSystem = false;
            if (sid > 0) {
                try {
                    var sm = s.getSkillManager(attackerObjGuid);
                    if (sm != null) {
                        handledBySkillSystem = sm.startCastSkill(
                                sid,
                                target,
                                (float) target.getPosX(),
                                (float) target.getPosY(),
                                (float) target.getPosZ(),
                                System.currentTimeMillis()
                        );
                    }
                } catch (Exception e) {
                    log.debug("startCastSkill failed: battleId={} attacker={} target={} skillId={}",
                            s.getBattleId(), attackerObjGuid, targetObjGuid, sid, e);
                }
            }

            // 兜底：仅在“普攻（sid<=0）”时使用，避免绕过技能系统的状态/冷却/沉默校验。
            if (!handledBySkillSystem && sid <= 0) {
                com.gzc.just.play.last.war.sceneserver.damage.DamageResult dmg = com.gzc.just.play.last.war.sceneserver.damage.DamageCalculator
                        .calculateNormalAttackDamage(attacker, target);
                target.takeFinalDamageWithPassive(
                        Math.max(0, dmg.getFinalDamage()),
                        attacker,
                        true,
                        dmg != null && dmg.isCritical(),
                        Math.max(0, dmg.getBaseDamage()),
                        System.currentTimeMillis()
                );


            }


            int afterHp = target.getCurrentHealth();

            if (target.isDead() && beforeHp > 0) {
                if (log.isInfoEnabled()) {
                    log.info("[BATTLE_DAMAGE] kill: battleId={} attacker={} target={} skillId={} hp {}->0 (bySkillSystem={})",
                            s.getBattleId(), attackerObjGuid, targetObjGuid, sid, beforeHp, handledBySkillSystem);
                }
            } else {


                if (log.isDebugEnabled()) {
                    log.debug("[BATTLE_DAMAGE] hit: battleId={} attacker={} target={} skillId={} hp {}->{} (bySkillSystem={})",
                            s.getBattleId(), attackerObjGuid, targetObjGuid, sid, beforeHp, afterHp, handledBySkillSystem);
                }
            }
        });
    }

    /**
     * GCToSS.LockTar：锁定目标。
     */
    public void handleLockTarget(Long userId, Long targetObjGuid) {
        if (userId == null || userId <= 0) {
            return;
        }
        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return;
        }
        var session = enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
        if (session == null) {
            return;
        }

        final long uid = userId;
        final long tid = (targetObjGuid != null) ? targetObjGuid : 0L;

        // 强 A 形态：写锁定目标统一收口到 battle command。
        session.submitCommand(s -> s.setLockedTarget(uid, tid));

        if (log.isDebugEnabled()) {
            log.debug("[BATTLE_TARGET] userId={} lockTarget={}", uid, tid);
        }
    }

    /**
     * MoveTar：目标点移动。
     */
    public void handleMoveToPosition(Long userId, double x, double z) {
        if (userId == null || userId <= 0) {
            return;
        }
        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return;
        }
        var session = enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
        if (session == null) {
            return;
        }

        final long uid = userId;
        final double fx = x;
        final double fz = z;

        // 强 A 形态：消息处理层只做解析与投递，移动/寻路/heroRuntime 写入统一收口到 battle command。
        session.submitCommand(s -> {
            Long heroObjGuid = s.getPlayerHeroObjGuid(uid);
            if (heroObjGuid == null || heroObjGuid <= 0) {
                return;
            }

            int ix = (int) Math.round(fx);
            int iz = (int) Math.round(fz);

            var rt = s.getHeroRuntime(heroObjGuid);
            int angle = (rt != null) ? rt.getAngle() : 0;
            s.updateHeroPos(heroObjGuid, ix, iz, angle);

            var unit = s.getUnit(heroObjGuid);
            if (unit == null) {
                return;
            }

            // 对齐 C++：被控/眩晕/定身时不允许自主移动。
            if (unit.isUnderControl() || unit.isStunned() || unit.isRooted()) {
                unit.stopMove(false);
                syncRejectedMoveStateIfNeeded(s, uid, heroObjGuid, unit);
                return;
            }

            // 对齐 C++ `StopAllSkill + IfMasterMoveAble`：
            // 若 running 技能不允许移动，则尝试取消；取消失败则拒绝本次移动。
            var sm = s.getSkillManager(heroObjGuid);
            if (sm != null && !sm.tryPrepareForMove()) {
                // 对齐 C++：USING 且不可停时，拒绝本次 MoveTar，并停止当前自主移动。
                unit.stopMove(false);
                syncRejectedMoveStateIfNeeded(s, uid, heroObjGuid, unit);
                return;
            }



            // MoveTar：目标点移动。当前阶段补齐 A* 基础设施：先尝试寻路，失败则回退为直线追目标。

            try {

                long now = System.currentTimeMillis();
                GridNavMap navMap = s.getNavMap();

                // 对齐 C++：寻路失败后 150ms 内不重复尝试（避免频繁重算/刷 CPU）。
                if (!unit.canAttemptPathFind(now)) {
                    unit.moveToPosition(fx, fz, DEFAULT_MOVE_SPEED);
                    return;
                }

                int sx = navMap.toCellX(unit.getPosX());
                int sy = navMap.toCellY(unit.getPosZ());
                int tx = navMap.toCellX(fx);
                int ty = navMap.toCellY(fz);

                // 动态阻挡：把“站立单位”离散为阻挡圆，参与 A* 可走性判定。
                // 注意：这里必须与 BattleSession.isDynamicBlockedAt 的碰撞规则一致（Group/All/NoImpact）。
                List<AStarPathFinder.CircleObstacle> obstacles = new ArrayList<>();

                if (unit.getImpactType() != GameUnit.ImpactType.NO_IMPACT) {
                    double moverRadius = unit.getCollisionRadius();
                    if (moverRadius <= 0) {
                        moverRadius = DEFAULT_UNIT_RADIUS;
                    }

                    for (var u : s.getAllUnits()) {
                        if (u == null || u == unit) {
                            continue;
                        }
                        // 对齐 C++：只把 Stand 的对象当阻挡（移动中的不当阻挡，避免互卡）。
                        if (u.isMoving()) {
                            continue;
                        }
                        if (!u.ifCanImpact() || u.isDead() || u.isDestroyed() || !u.isActive()) {
                            continue;
                        }
                        if (!unit.canCollideWith(u)) {
                            continue;
                        }

                        double dx = u.getPosX() - unit.getPosX();
                        double dz = u.getPosZ() - unit.getPosZ();
                        if (Math.abs(dx) > DYNAMIC_BLOCK_NEAR_RANGE || Math.abs(dz) > DYNAMIC_BLOCK_NEAR_RANGE) {
                            continue;
                        }

                        double r = Math.max(0.0, u.getCollisionRadius()) + moverRadius;
                        if (r <= 0) {
                            r = DEFAULT_UNIT_RADIUS + moverRadius;
                        }
                        obstacles.add(new AStarPathFinder.CircleObstacle(u.getPosX(), u.getPosZ(), r));
                    }
                }



                boolean hasDynamicBlock = !obstacles.isEmpty();
                long cacheKey = 0;
                LruPathCache cache = null;
                List<AStarPathResult.Cell> path = null;

                if (!hasDynamicBlock) {
                    cacheKey = packPathKey(sx, sy, tx, ty, true);
                    cache = PATH_CACHES.computeIfAbsent(navMap, m -> new LruPathCache(PATH_CACHE_MAX_ENTRIES_PER_MAP));
                    path = cache.get(cacheKey);
                }

                if (path == null) {
                    AStarPathFinder.DynamicBlockProvider dyn = new AStarPathFinder.CircleDynamicBlockProvider(navMap, obstacles);
                    AStarPathResult res = A_STAR.findPath(navMap, sx, sy, tx, ty, true, dyn, A_STAR_OPTIONS);

                    if (res.isSuccess() && res.getPath() != null && res.getPath().size() > 1) {
                        path = res.getPath();
                        if (!hasDynamicBlock && cache != null) {
                            cache.put(cacheKey, path);
                        }
                    } else {
                        unit.markPathFindFailed(now);
                    }
                }

                if (path != null && path.size() > 1) {
                    List<WorldPoint> waypoints = new ArrayList<>();
                    // 路径包含起点，跳过起点，仅给后续 waypoint。
                    for (int i = 1; i < path.size(); i++) {
                        var c = path.get(i);
                        waypoints.add(new WorldPoint(navMap.cellCenterX(c.x()), navMap.cellCenterZ(c.y())));
                    }
                    unit.moveToPositionWithPath(waypoints, fx, fz, DEFAULT_MOVE_SPEED);
                } else {
                    unit.moveToPosition(fx, fz, DEFAULT_MOVE_SPEED);
                }
            } catch (Exception e) {
                // 寻路是增强能力，任何异常都不应影响 battle 线程；回退直线移动。
                try {
                    unit.markPathFindFailed(System.currentTimeMillis());
                } catch (Exception ignore) {
                }
                unit.moveToPosition(fx, fz, DEFAULT_MOVE_SPEED);
                log.debug("A* pathfinding failed, fallback to direct MoveTar: userId={} battleId={} target=({}, {})", uid, s.getBattleId(), fx, fz, e);
            }
        });
    }

    private long resolveAttackTargetObjGuid(com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession session,
                                           com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit attacker,
                                           long playerGuid) {
        Long locked = session.getLockedTarget(playerGuid);
        if (locked != null && locked > 0) {
            var t = session.getUnit(locked);
            if (t != null && !t.isDead() && com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp.isEnemy(attacker.getCamp(), t.getCamp())) {
                return locked;
            }
        }

        // 兜底：选择“敌方单位”，优先级按 C++ `CSSGameUnit::GetHateLevel` 对齐；同优先级下取最近。
        double ax = attacker.getPosX();
        double az = attacker.getPosZ();

        double maxAcquireRange = 60.0;
        double maxR2 = maxAcquireRange * maxAcquireRange;

        long bestObjGuid = 0;
        int bestHate = Integer.MAX_VALUE;
        double bestD2 = Double.MAX_VALUE;

        for (var unit : session.getAllUnits()) {
            if (unit == null || unit.isDead()) {
                continue;
            }
            if (unit.getObjectId() == attacker.getObjectId()) {
                continue;
            }
            if (!com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp.isEnemy(attacker.getCamp(), unit.getCamp())) {
                continue;
            }

            double dx = unit.getPosX() - ax;
            double dz = unit.getPosZ() - az;
            double d2 = dx * dx + dz * dz;
            if (d2 > maxR2) {
                continue;
            }

            int hate = getHateLevel(session, attacker, unit);
            if (hate < bestHate || (hate == bestHate && d2 < bestD2)) {
                bestHate = hate;
                bestD2 = d2;
                bestObjGuid = unit.getObjectId();
            }
        }

        return bestObjGuid;

    }

    /**
     * 对齐 C++ `CSSGameUnit::GetHateLevel`：在“无锁定目标”时，为自动选敌提供类型优先级。
     */
    private static int getHateLevel(com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession session,
                                   com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit self,
                                   com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit enemy) {
        if (session == null || self == null || enemy == null) {
            return Integer.MAX_VALUE;
        }

        com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit beAtkOurTeamGo = null;
        long atkGuid = enemy.getCurrentAttackerObjGuid();
        if (atkGuid > 0) {
            beAtkOurTeamGo = session.getUnit(atkGuid);
        }

        boolean selfIsBuilding = enemyIsBuilding(self);

        boolean enemyIsHero = enemy.isHero();
        boolean enemyIsNpc = enemy.isNPC();
        boolean enemyIsSoldier = enemy.isSoldier();
        boolean enemyIsWild = enemy.getObjectType() == com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType.MONSTER;
        boolean enemyIsBuilding = enemyIsBuilding(enemy);

        if (selfIsBuilding) {
            if (beAtkOurTeamGo != null && beAtkOurTeamGo.isHero()) {
                if (enemyIsHero) {
                    return 1;
                }
                if (enemyIsNpc) {
                    return 2;
                }
            }

            if (enemyIsNpc) {
                return 3;
            }
            if (enemyIsHero) {
                return 4;
            }

        } else {
            if (beAtkOurTeamGo != null && beAtkOurTeamGo.isHero()) {
                if (enemyIsHero) {
                    return 1;
                }
                if (enemyIsSoldier) {
                    return 2;
                }
            }

            if (enemyIsSoldier || enemyIsWild) {
                return 6;
            }
            if (enemyIsBuilding) {
                return 7;
            }
            if (enemyIsHero) {
                return 8;
            }
        }

        return Integer.MAX_VALUE - 1;
    }

    private static boolean enemyIsBuilding(com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit unit) {
        return unit != null && unit.getObjectType() == com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType.BUILDING;
    }

    /**
     * 输入被拒绝后，显式做一次状态回显（USING/RELEASING/... 或 Free）并节流，压低客户端表现抖动。
     */
    private void syncRejectedMoveStateIfNeeded(com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession session,
                                               long playerGuid,
                                               long objGuid,
                                               GameUnit unit) {
        if (session == null || unit == null || objGuid <= 0 || playerGuid <= 0) {
            return;
        }

        long now = System.currentTimeMillis();
        String throttleKey = buildMoveRejectStateThrottleKey(playerGuid, unit);
        long last = moveRejectStateSyncAt.getOrDefault(throttleKey, 0L);
        if (now - last < MOVE_REJECT_STATE_SYNC_INTERVAL_MS) {
            return;
        }
        moveRejectStateSyncAt.put(throttleKey, now);

        if (unit.isInSkillSyncState()) {
            sendSkillStateSnapshotNow(session, objGuid, unit);
            return;
        }

        sendFreeStateSnapshotNow(session, objGuid, unit);
    }

    private String buildMoveRejectStateThrottleKey(long playerGuid, GameUnit unit) {
        int stateBucket;
        if (unit != null && unit.isInSkillSyncState()) {
            var state = unit.getSkillSyncState();
            if (state == com.gzc.just.play.last.war.sceneserver.skill.SkillState.PREPARING) {
                stateBucket = 1;
            } else if (state == com.gzc.just.play.last.war.sceneserver.skill.SkillState.RELEASING) {
                stateBucket = 2;
            } else if (state == com.gzc.just.play.last.war.sceneserver.skill.SkillState.USING) {
                stateBucket = 3;
            } else {
                stateBucket = 4;
            }
        } else {
            stateBucket = 10;
        }
        return playerGuid + ":" + stateBucket;
    }

    private void sendSkillStateSnapshotNow(com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession session,

                                           long objGuid,
                                           GameUnit unit) {
        var state = unit.getSkillSyncState();
        if (state == null || !state.isRunning()) {
            sendFreeStateSnapshotNow(session, objGuid, unit);
            return;
        }

        int x = (int) Math.round(unit.getPosX());
        int z = (int) Math.round(unit.getPosZ());
        int angle = normalizeAngleDeg((int) Math.round(Math.toDegrees(unit.getDirectionAngle())));
        int skillId = Math.max(0, unit.getSkillSyncSkillId());
        long tarGuid = Math.max(0L, unit.getSkillSyncTargetGuid());

        com.google.protobuf.Message msg;
        int msgId;
        if (state == com.gzc.just.play.last.war.sceneserver.skill.SkillState.PREPARING) {
            msg = GSToGC.PrepareSkillState.newBuilder()
                    .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectPrepareSkillState)
                    .setObjguid(objGuid)
                    .setSkillid(skillId)
                    .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                    .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                    .setTarguid(tarGuid)
                    .setSpeed((int) Math.max(0, Math.round(unit.getMoveSpeed())))
                    .build();
            msgId = GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectPrepareSkillState_VALUE;
        } else if (state == com.gzc.just.play.last.war.sceneserver.skill.SkillState.RELEASING) {
            msg = GSToGC.ReleasingSkillState.newBuilder()
                    .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectReleaseSkillState)
                    .setObjguid(objGuid)
                    .setSkillid(skillId)
                    .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                    .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                    .setTarguid(tarGuid)
                    .build();
            msgId = GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectReleaseSkillState_VALUE;
        } else if (state == com.gzc.just.play.last.war.sceneserver.skill.SkillState.USING) {
            msg = GSToGC.UsingSkillState.newBuilder()
                    .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectUsingSkillState)
                    .setObjguid(objGuid)
                    .setSkillid(skillId)
                    .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                    .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                    .setTarguid(tarGuid)
                    .build();
            msgId = GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectUsingSkillState_VALUE;
        } else if (state == com.gzc.just.play.last.war.sceneserver.skill.SkillState.LASTING) {
            msg = GSToGC.LastingSkillState.newBuilder()
                    .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectLastingSkillState)
                    .setObjguid(objGuid)
                    .setSkillid(skillId)
                    .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                    .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                    .setTarguid(tarGuid)
                    .build();
            msgId = GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectLastingSkillState_VALUE;
        } else {
            sendFreeStateSnapshotNow(session, objGuid, unit);
            return;
        }

        if (session.getSightSystem() != null) {
            session.getSightSystem().aoiSendToVisibleWatchers(objGuid, msgId, msg);
        } else {
            enhancedBattleSessionManager.broadcastToBattle(session.getBattleId(), msg, msgId);
        }
    }

    private void sendFreeStateSnapshotNow(com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession session,
                                          long objGuid,
                                          GameUnit unit) {
        int x = (int) Math.round(unit.getPosX());
        int z = (int) Math.round(unit.getPosZ());
        int angle = normalizeAngleDeg((int) Math.round(Math.toDegrees(unit.getDirectionAngle())));

        GSToGC.FreeState free = GSToGC.FreeState.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState)
                .setObjguid(objGuid)
                .setPos(GSToGC.Pos.newBuilder().setX(x).setZ(z).build())
                .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                .build();

        if (session.getSightSystem() != null) {
            session.getSightSystem().aoiSendToVisibleWatchers(objGuid, GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState_VALUE, free);
        } else {
            enhancedBattleSessionManager.broadcastToBattle(session.getBattleId(), free, GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState_VALUE);
        }
    }

    public void handleStopMove(Long userId) {

        if (userId == null || userId <= 0) {
            return;
        }

        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return;
        }

        var session = enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
        if (session == null) {
            return;
        }

        final long uid = userId;

        // 强 A 形态：StopMove 只投递 command。
        session.submitCommand(s -> {
            moveStates.remove(uid);

            Long heroObjGuid = s.getPlayerHeroObjGuid(uid);
            if (heroObjGuid == null || heroObjGuid <= 0) {
                return;
            }

            var unit = s.getUnit(heroObjGuid);
            if (unit == null) {
                return;
            }

            unit.stopMove();

            int ix = (int) Math.round(unit.getPosX());
            int iz = (int) Math.round(unit.getPosZ());
            int angle = normalizeAngleDeg((int) Math.round(Math.toDegrees(unit.getDirectionAngle())));
            s.updateHeroPos(heroObjGuid, ix, iz, angle);

            var free = GSToGC.FreeState.newBuilder()
                    .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState)
                    .setObjguid(heroObjGuid)
                    .setPos(GSToGC.Pos.newBuilder().setX(ix).setZ(iz).build())
                    .setDir(GSToGC.Dir.newBuilder().setAngle(angle).build())
                    .build();

            enhancedBattleSessionManager.broadcastToBattle(
                    s.getBattleId(),
                    free,
                    GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState_VALUE
            );
        });
    }

    private static int normalizeAngleDeg(int angle) {
        angle %= 360;
        if (angle < 0) {
            angle += 360;
        }
        return angle;
    }

    public void handlePlayerDisconnect(Long userId) {
        if (userId == null || userId <= 0) {
            return;
        }

        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle != null && battle.getBattleId() > 0) {
            var session = enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
            if (session != null) {
                final long uid = userId;

                // 强 A 形态：断线清理也尽量收口到 battle command。
                session.submitCommand(s -> {
                    moveStates.remove(uid);
                    battleService.handlePlayerDisconnection(uid);
                });
                return;
            }
        }

        // 无 battle session 时，退化为直接清理（通常表示已离场或未入场）。
        moveStates.remove(userId);
        battleService.handlePlayerDisconnection(userId);
    }

    public void handleQuickBattleEnd(Long userId) {
        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle != null) {
            log.info("玩家请求快速结束战斗: userId={}, battleId={}", userId, battle.getBattleId());
        }
    }

    // ===== 辅助方法 =====
    private int mapBattleState(BattleInfo.BattleStatus status) {
        if (status == null) {
            return 0;
        }
        return switch (status) {
            case WAITING -> 1;      // 预留，未使用
            case SELECTING_HERO -> 2; // 选英雄
            case SELECTING_RUNE -> 4; // 选符文（对齐 C++）
            case LOADING -> 3;      // 加载中
            case IN_PROGRESS -> 5;  // 战斗中
            case FINISHED, CANCELLED -> 7; // 已结束
        };

    }

    private int estimateStateTimeLeft(BattleInfo battle) {
        if (battle == null) {
            return 0;
        }
        long now = System.currentTimeMillis();
        return switch (battle.getStatus()) {
            case SELECTING_HERO -> calcTimeLeft(battle.getSelectHeroDeadline(), now);
            case SELECTING_RUNE -> calcTimeLeft(battle.getSelectRuneDeadline(), now);
            case LOADING -> calcTimeLeft(battle.getLoadingDeadline(), now);
            default -> 0;
        };

    }

    private int calcTimeLeft(Long deadline, long now) {
        if (deadline == null) return 0;
        long left = deadline - now;
        return (int) Math.max(0, left / 1000);
    }

    private GSToGC.NotifyReconnectInfo buildReconnectInfo(BattleInfo battle, BattleUserInfo currentUserInfo) {
        GSToGC.NotifyReconnectInfo.Builder builder = GSToGC.NotifyReconnectInfo.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromCS_NotifyReconnectInfo)
                .setBattlestate(mapBattleState(battle != null ? battle.getStatus() : null))
                .setRemainTimes(estimateStateTimeLeft(battle))
                .setIfob(currentUserInfo != null && Boolean.TRUE.equals(currentUserInfo.getIsObserver()));

        if (battle == null || battle.getBattleUsers() == null) {
            return builder.build();
        }

        int fallbackSeat = 1;
        for (BattleUserInfo info : battle.getBattleUsers().values()) {
            if (info == null || info.getUserId() <= 0) {
                continue;
            }
            int seat = info.getPosition() > 0 ? info.getPosition() : fallbackSeat;
            boolean heroSelected = info.getHeroChoosed()
                    || (battle.getStatus() == BattleInfo.BattleStatus.IN_PROGRESS
                    && info.getCharacterTypeId() != null
                    && info.getCharacterTypeId() > 0);
            builder.addReconnectinfo(GSToGC.NotifyReconnectInfo.ReconnectInfo.newBuilder()
                    .setPos(seat)
                    .setGuid(info.getUserId())
                    .setNickname(info.getNickname() != null ? info.getNickname() : "")
                    .setHeroid(info.getCharacterTypeId() != null ? Math.max(0, info.getCharacterTypeId()) : 0)
                    .setIfselected(heroSelected)
                    .build());
            fallbackSeat++;
        }


        return builder.build();
    }

    // ===== 结果封装 =====

    public static class EnterBattleResult {
        private int errorCode;
        private boolean reconnect;
        private GSToGC.NotifyReconnectInfo reconnectInfo;
        private GSToGC.HeroList heroList;
        private GSToGC.BattleStateChange battleStateChange;


        public int getErrorCode() {
            return errorCode;
        }

        public void setErrorCode(int errorCode) {
            this.errorCode = errorCode;
        }

        public boolean isReconnect() {
            return reconnect;
        }

        public void setReconnect(boolean reconnect) {
            this.reconnect = reconnect;
        }

        public GSToGC.NotifyReconnectInfo getReconnectInfo() {
            return reconnectInfo;
        }

        public void setReconnectInfo(GSToGC.NotifyReconnectInfo reconnectInfo) {
            this.reconnectInfo = reconnectInfo;
        }

        public GSToGC.HeroList getHeroList() {
            return heroList;
        }

        public void setHeroList(GSToGC.HeroList heroList) {
            this.heroList = heroList;
        }


        public GSToGC.BattleStateChange getBattleStateChange() {
            return battleStateChange;
        }

        public void setBattleStateChange(GSToGC.BattleStateChange battleStateChange) {
            this.battleStateChange = battleStateChange;
        }

        public boolean isSuccess() {
            return errorCode == ERR_OK;
        }
    }

    public static class MoveDirResult {
        private int errorCode;
        private double normalizedDirX;
        private double normalizedDirZ;
        private double speed;

        public int getErrorCode() {
            return errorCode;
        }

        public void setErrorCode(int errorCode) {
            this.errorCode = errorCode;
        }

        public double getNormalizedDirX() {
            return normalizedDirX;
        }

        public void setNormalizedDirX(double normalizedDirX) {
            this.normalizedDirX = normalizedDirX;
        }

        public double getNormalizedDirZ() {
            return normalizedDirZ;
        }

        public void setNormalizedDirZ(double normalizedDirZ) {
            this.normalizedDirZ = normalizedDirZ;
        }

        public double getSpeed() {
            return speed;
        }

        public void setSpeed(double speed) {
            this.speed = speed;
        }

        public boolean isSuccess() {
            return errorCode == ERR_OK;
        }
    }

    private static long packPathKey(int sx, int sy, int tx, int ty, boolean ifToTarget) {
        // sx/sy/tx/ty 各 16bit（假设地图维度 <= 65535），再额外带 1bit ifToTarget。
        // 为避免与 ty 的最低位冲突，保留 bit0 给 ifToTarget：ty 放在 bit1~16。
        long key = 0;
        key |= ((long) (sx & 0xffff)) << 48;
        key |= ((long) (sy & 0xffff)) << 32;
        key |= ((long) (tx & 0xffff)) << 17;
        key |= ((long) (ty & 0xffff)) << 1;
        key |= (ifToTarget ? 1L : 0L);
        return key;
    }

    private static final class LruPathCache {
        private final int maxEntries;
        private final java.util.LinkedHashMap<Long, List<AStarPathResult.Cell>> map;

        private LruPathCache(int maxEntries) {
            this.maxEntries = Math.max(16, maxEntries);
            this.map = new java.util.LinkedHashMap<>(256, 0.75f, true);
        }

        public synchronized List<AStarPathResult.Cell> get(long key) {
            return map.get(key);
        }

        public synchronized void put(long key, List<AStarPathResult.Cell> path) {
            if (path == null || path.isEmpty()) {
                return;
            }
            map.put(key, List.copyOf(path));
            if (map.size() > maxEntries) {
                // 移除最老的 entry
                java.util.Iterator<Long> it = map.keySet().iterator();
                if (it.hasNext()) {
                    it.next();
                    it.remove();
                }
            }
        }
    }

    private static class MoveState {
        private double dirX;
        private double dirZ;
        private double speed;
        private long lastUpdateMillis;

        public double getDirX() {
            return dirX;
        }

        public void setDirX(double dirX) {
            this.dirX = dirX;
        }

        public double getDirZ() {
            return dirZ;
        }

        public void setDirZ(double dirZ) {
            this.dirZ = dirZ;
        }

        public double getSpeed() {
            return speed;
        }

        public void setSpeed(double speed) {
            this.speed = speed;
        }

        public long getLastUpdateMillis() {
            return lastUpdateMillis;
        }

        public void setLastUpdateMillis(long lastUpdateMillis) {
            this.lastUpdateMillis = lastUpdateMillis;
        }
    }
}
