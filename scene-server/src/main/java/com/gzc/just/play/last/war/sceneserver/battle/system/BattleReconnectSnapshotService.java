package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.Map;
import java.util.function.LongFunction;
import javax.inject.Inject;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleSeed;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.NullPlayerBattleStatsProvider;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleOutboundGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerRuntimeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

/**
 * 重连快照能力承载者（B3）：rush timing 状态机 + 4 个私有快照方法。
 *
 * <p>从 {@code BattleSession} 迁出，保持 C++ 对齐的时区语义逐字不变：
 * rush 解锁由「开局时刻 + 延迟」推进，delay/span 快照按解锁状态分别下发。
 * 本类不反向依赖战斗根对象：单位查询走 {@link BattleUnitLookup}，出站走
 * {@link BattleOutboundGateway}，玩家数据走 {@link BattlePlayerRuntimeService}。
 */
@BattleScope
public class BattleReconnectSnapshotService implements InBattleService {

    private final long battleId;

    private final BattleOutboundGateway outboundGateway;

    private final BattlePlayerRuntimeService playerRuntimeService;

    private final BattleUnitLookup unitLookup;

    private LongFunction<BattleUserInfo> playerBattleStatsProvider;

    private long battleRushDelayMillis;

    private long battleInProgressStartTimeMillis;

    private boolean battleRushNpcUnlocked;

    private long battleRushNpcTimeMillis;

    /**
     * 构造承载者。
     *
     * @param battleId 战斗 ID
     * @param outboundGateway 出站网关（提供单播与广播回调）
     * @param playerRuntimeService 玩家运行态服务
     * @param unitLookup 单位只读查询
     * @param playerBattleStatsProvider 玩家战绩提供者
     */
    @Inject
    public BattleReconnectSnapshotService(BattleSeed seed,
        BattleOutboundGateway outboundGateway, BattlePlayerRuntimeService playerRuntimeService,
        BattleUnitLookup unitLookup) {
        this(seed.getBattleId(), outboundGateway,
            playerRuntimeService, unitLookup, new NullPlayerBattleStatsProvider());
    }

    public BattleReconnectSnapshotService(long battleId, BattleOutboundGateway outboundGateway,
        BattlePlayerRuntimeService playerRuntimeService, BattleUnitLookup unitLookup,
        LongFunction<BattleUserInfo> playerBattleStatsProvider) {
        this.battleId = battleId;
        this.outboundGateway = outboundGateway;
        this.playerRuntimeService = playerRuntimeService;
        this.unitLookup = unitLookup;
        this.playerBattleStatsProvider = playerBattleStatsProvider;
    }

    /** 同步玩家战绩提供者（装配期由根对象 setter 委托）。 */
    public void setPlayerBattleStatsProvider(LongFunction<BattleUserInfo> provider) {
        this.playerBattleStatsProvider = provider;
    }

    /** 设置 rush 延迟（对齐 C++ SetBattleRushDelayMillis，负值归零）。 */
    public void setBattleRushDelayMillis(long battleRushDelayMillis) {
        this.battleRushDelayMillis = Math.max(0L, battleRushDelayMillis);
    }

    /** 进入 IN_PROGRESS 时初始化 rush 时点（对齐 C++ CSSBattle::SetBattleState）。 */
    public void initializeRushTiming(long nowMillis) {
        battleInProgressStartTimeMillis = nowMillis;
        battleRushNpcUnlocked = battleRushDelayMillis <= 0;
        battleRushNpcTimeMillis = battleRushNpcUnlocked ? battleInProgressStartTimeMillis : 0L;
    }

    /** 按当前时刻推进 rush 解锁状态（对齐 C++ 的单标量 CD 时间模型）。 */
    public void refreshBattleRushTimingState(long nowMillis) {
        if (battleInProgressStartTimeMillis <= 0 || battleRushNpcUnlocked) {
            return;
        }
        if (battleRushDelayMillis <= 0) {
            battleRushNpcUnlocked = true;
            battleRushNpcTimeMillis = battleInProgressStartTimeMillis;
        }
        long elapsedMillis = Math.max(0L, nowMillis - battleInProgressStartTimeMillis);
        if (elapsedMillis >= battleRushDelayMillis) {
            battleRushNpcUnlocked = true;
            battleRushNpcTimeMillis = nowMillis;
        }
    }

    /** 重连时补发 battle delay/span 时点快照。 */
    public void sendReconnectBattleTimingSnapshots(long playerGuid) {
        if (playerGuid <= 0 || outboundGateway.getBattleUnicastOutboundInternal() == null) {
            return;
        }
        long nowMillis = System.currentTimeMillis();
        refreshBattleRushTimingState(nowMillis);
        sendBattleDelayTimeSnapshotToUser(playerGuid, nowMillis);
        sendBattleSpanTimeSnapshotToUser(playerGuid);
    }

    /**
     * 开局向所有玩家下发完整出兵延迟，对齐 C++ {@code SSBattle.cpp:410} 英雄初始化循环里的
     * {@code SyncBattleDelayTime(piUser)}（此时尚未置 Playing，{@code spanTime = 0}）。
     */
    public void sendInitialBattleDelayTimeToAll() {
        if (battleRushDelayMillis <= 0
            || outboundGateway.getBattleUnicastOutboundInternal() == null) {
            return;
        }
        sendBattleDelayTimeToAll(battleRushDelayMillis);
    }

    /**
     * battle tick 推进 rush 状态机；解锁瞬间对齐 C++ {@code SSBattle.cpp:553-562}
     * 循环 {@code SyncBattleSpanTime(piUser)} 广播游戏计时起点。
     *
     * @param nowMillis 当前时间戳（毫秒）
     */
    public void tickBattleRushTiming(long nowMillis) {
        boolean wasUnlocked = battleRushNpcUnlocked;
        refreshBattleRushTimingState(nowMillis);
        if (!wasUnlocked && battleRushNpcUnlocked) {
            for (Long playerGuid : playerRuntimeService.getPlayerRegistry().getPlayerToHeroObjGuidMap().keySet()) {
                if (playerGuid == null || playerGuid <= 0) {
                    continue;
                }
                sendBattleSpanTimeSnapshotToUser(playerGuid);
            }
        }
    }

    private void sendBattleDelayTimeToAll(long delayMillis) {
        if (delayMillis <= 0) {
            return;
        }
        for (Long playerGuid : playerRuntimeService.getPlayerRegistry().getPlayerToHeroObjGuidMap().keySet()) {
            if (playerGuid == null || playerGuid <= 0) {
                continue;
            }
            sendBattleDelayTimeToUser(playerGuid, delayMillis);
        }
    }

    private void sendBattleDelayTimeSnapshotToUser(long playerGuid, long nowMillis) {
        if (outboundGateway.getBattleUnicastOutboundInternal() == null
            || battleInProgressStartTimeMillis <= 0
            || battleRushNpcUnlocked
            || battleRushDelayMillis <= 0) {
            return;
        }
        long elapsedMillis = Math.max(0L, nowMillis - battleInProgressStartTimeMillis);
        sendBattleDelayTimeToUser(playerGuid, battleRushDelayMillis - elapsedMillis);
    }

    private void sendBattleDelayTimeToUser(long playerGuid, long delayMillis) {
        if (delayMillis <= 0 || outboundGateway.getBattleUnicastOutboundInternal() == null) {
            return;
        }
        GSToGC.BattleDelayTime msg = GSToGC.BattleDelayTime.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleDelayTime)
            .setDelayTime(delayMillis)
            .build();
        outboundGateway.getBattleUnicastOutboundInternal().sendToUser(
            playerGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleDelayTime_VALUE,
            msg.toByteArray());
    }

    private void sendBattleSpanTimeSnapshotToUser(long playerGuid) {
        if (outboundGateway.getBattleUnicastOutboundInternal() == null
            || !battleRushNpcUnlocked
            || battleRushNpcTimeMillis <= 0) {
            return;
        }
        GSToGC.BattleSpanTime msg = GSToGC.BattleSpanTime.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleSpanTime)
            .setSpanTime(battleRushNpcTimeMillis)
            .build();
        outboundGateway.getBattleUnicastOutboundInternal().sendToUser(
            playerGuid,
            GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleSpanTime_VALUE,
            msg.toByteArray());
    }

    /** 广播全部英雄信息快照（对齐 C++ BroadcastBattleHeroInfo）。 */
    public void broadcastBattleHeroInfoSnapshot() {
        if (outboundGateway.getBattleOutboundInternal() == null) {
            return;
        }
        GSToGC.BroadcastBattleHeroInfo.Builder msg = GSToGC.BroadcastBattleHeroInfo.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_BroadcastBattleHeroInfo);
        Map<Long, Long> playerToHero = playerRuntimeService.getPlayerRegistry().getPlayerToHeroObjGuidMap();
        for (Map.Entry<Long, Long> entry : playerToHero.entrySet()) {
            Long playerGuid = entry.getKey();
            Long heroObjGuid = entry.getValue();
            if (playerGuid == null || playerGuid <= 0 || heroObjGuid == null || heroObjGuid <= 0) {
                continue;
            }
            GameUnit unit = unitLookup.getUnit(heroObjGuid);
            if (!(unit instanceof Hero hero)) {
                continue;
            }
            BattleUserInfo playerStats = playerBattleStatsProvider != null
                ? playerBattleStatsProvider.apply(playerGuid) : null;
            String nickname = playerStats != null && playerStats.getNickname() != null
                && !playerStats.getNickname().isBlank()
                    ? playerStats.getNickname() : hero.getNickname();
            int heroTypeId = playerStats != null && playerStats.getCharacterTypeId() != null
                && playerStats.getCharacterTypeId() > 0
                    ? playerStats.getCharacterTypeId() : hero.getHeroTypeId();
            int assist = playerStats != null
                ? Math.max(0, playerStats.getAssists()) : Math.max(0, hero.getAssistCount());
            msg.addHeroinfo(GSToGC.BroadcastBattleHeroInfo.HeroInfo.newBuilder()
                .setGuid(hero.getObjectId())
                .setMasterguid(playerGuid)
                .setNickname(nickname != null ? nickname : "")
                .setLevel(Math.max(1, hero.getLevel()))
                .setCampid(hero.getCamp() != null ? hero.getCamp().getCode() : 0)
                .setKills(playerStats != null ? Math.max(0, playerStats.getKills()) : 0)
                .setDeadtimes(playerStats != null ? Math.max(0, playerStats.getDeaths()) : 0)
                .setHp(Math.max(0, hero.getCurrentHealth()))
                .setMp(Math.max(0, hero.getCurrentMana()))
                .setHeroid(Math.max(0, heroTypeId))
                .setHeadid(Math.max(0, heroTypeId))
                .setPos(playerStats != null ? Math.max(0, playerStats.getPosition()) : 0)
                .setAssist(Math.max(0, assist))
                .build());
        }
        if (msg.getHeroinfoCount() <= 0) {
            return;
        }
        outboundGateway.getBattleOutboundInternal().broadcast(
            battleId,
            msg.build(),
            GSToGC.MsgID.eMsgToGCFromGS_BroadcastBattleHeroInfo_VALUE);
    }
}
