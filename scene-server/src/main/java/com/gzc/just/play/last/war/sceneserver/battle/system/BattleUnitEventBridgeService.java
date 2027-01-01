package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.function.LongFunction;
import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleMapNpcManager;
import com.gzc.just.play.last.war.sceneserver.battle.manager.NullPlayerBattleStatsProvider;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleGuideAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleLifecycleAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerIntentLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUserInfoWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.NpcAccess;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;

/**
 * 战斗单位事件桥：承接 GameUnitListener 事件与 battle 内副作用编排。
 * <p>
 * 当前统一收口：
 * - HP/MP 变化广播
 * - BattleUserInfo 的血量/存活/击杀/死亡统计回写
 * - 死亡后的引导规则回写
 * - 祭坛兵 / 祭坛建筑 / 野怪死亡后的 spawn 运行态回写
 */
@BattleScope
public class BattleUnitEventBridgeService implements InBattleService {

    /** 战斗中用户信息 pojo 的具名更新入口，由编译期图注入。 */
    private final BattleUserInfoWriteDao battleUserInfoWriteDao;

    /** NPC 就近业务规则窄接口，由编译期图注入。 */
    private final NpcAccess npcAccess;

    private static final LongFunction<BattleUserInfo> EMPTY_PLAYER_BATTLE_STATS_PROVIDER =
        new NullPlayerBattleStatsProvider();

    final BattleUnitSpaceLookup unitSpace;

    final BattleGuideAccess guideAccess;

    final BattleNotifyGateway notifyGateway;

    final BattleLifecycleAccess lifecycle;

    final BattlePlayerIntentLookup intent;

    final BattleIdentityAccess identity;

    final BattleNotifyService notifyService;

    final GuideKillNotifyService guideKillNotify;

    final BattleSpawnSystem spawnSystem;

    final BattleMapNpcManager mapNpcManager;

    LongFunction<BattleUserInfo> playerBattleStatsProvider = EMPTY_PLAYER_BATTLE_STATS_PROVIDER;

    private final BattleUnitAccessFallbackService accessFallback;

    @Inject

    public BattleUnitEventBridgeService(BattleUnitSpaceLookup unitSpace,
        BattleGuideAccess guideAccess, BattleNotifyGateway notifyGateway,
        BattleLifecycleAccess lifecycle, BattlePlayerIntentLookup intent,
        BattleIdentityAccess identity,
        BattleNotifyService notifyService,
        GuideKillNotifyService guideKillNotify,
        BattleSpawnSystem spawnSystem, BattleUnitAccessFallbackService accessFallback, NpcAccess npcAccess,
            BattleUserInfoWriteDao battleUserInfoWriteDao) {
        this.battleUserInfoWriteDao = battleUserInfoWriteDao;

        this.npcAccess = npcAccess;
        this.accessFallback = accessFallback;
        this.unitSpace = unitSpace;
        this.guideAccess = guideAccess;
        this.notifyGateway = notifyGateway;
        this.lifecycle = lifecycle;
        this.intent = intent;
        this.identity = identity;
        this.notifyService = notifyService;
        this.guideKillNotify = guideKillNotify;
        this.spawnSystem = spawnSystem;
        this.mapNpcManager = unitSpace.getMapNpcManager();
    }

    public void setPlayerBattleStatsProvider(LongFunction<BattleUserInfo> playerBattleStatsProvider) {
        this.playerBattleStatsProvider = playerBattleStatsProvider != null
            ? playerBattleStatsProvider
            : EMPTY_PLAYER_BATTLE_STATS_PROVIDER;
    }

    /** 记录一次击杀。 */
    public void recordKill(BattleUserInfo stats) {
        battleUserInfoWriteDao.setKills(stats, stats.getKills() + 1);
    }

    /** 记录一次死亡。 */
    public void recordDeath(BattleUserInfo stats) {
        battleUserInfoWriteDao.setDeaths(stats, stats.getDeaths() + 1);
    }

    /** 记录一次助攻。 */
    public void recordAssist(BattleUserInfo stats) {
        battleUserInfoWriteDao.setAssists(stats, stats.getAssists() + 1);
    }

    /** 记录一次摧毁建筑。 */
    public void recordDestroyBuilding(BattleUserInfo stats) {
        battleUserInfoWriteDao.setDestroyBuildingCount(stats, stats.getDestroyBuildingCount() + 1);
    }

    /** 记录一次最后一击。 */
    public void recordLastHit(BattleUserInfo stats) {
        battleUserInfoWriteDao.setLastHitCount(stats, stats.getLastHitCount() + 1);
    }

    public GameUnitListener createListener(long objGuid) {
        return new UnitBroadcastListener(this, objGuid, accessFallback, npcAccess);
    }

}
