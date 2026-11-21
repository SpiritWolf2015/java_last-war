package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.LongFunction;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.finish.BattleFinishRulesService;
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
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitUtils;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 战斗单位事件桥：承接 GameUnitListener 事件与 battle 内副作用编排。
 * <p>
 * 当前统一收口：
 * - HP/MP 变化广播
 * - BattleUserInfo 的血量/存活/击杀/死亡统计回写
 * - 死亡后的引导规则回写
 * - 祭坛兵 / 祭坛建筑 / 野怪死亡后的 spawn 运行态回写
 */
public class BattleUnitEventBridgeService implements InBattleService {

    private static final LongFunction<BattleUserInfo> EMPTY_PLAYER_BATTLE_STATS_PROVIDER =
        new NullPlayerBattleStatsProvider();

    private static final long ASSIST_WINDOW_MILLIS = 10_000L;

    private final BattleUnitSpaceLookup unitSpace;

    private final BattleGuideAccess guideAccess;

    private final BattleNotifyGateway notifyGateway;

    private final BattleLifecycleAccess lifecycle;

    private final BattlePlayerIntentLookup intent;

    private final BattleIdentityAccess identity;

    private final BattleNotifyService notifyService;

    private final BattleSpawnSystem spawnSystem;

    private final BattleMapNpcManager mapNpcManager;

    private LongFunction<BattleUserInfo> playerBattleStatsProvider = EMPTY_PLAYER_BATTLE_STATS_PROVIDER;

    public BattleUnitEventBridgeService(BattleUnitSpaceLookup unitSpace,
        BattleGuideAccess guideAccess, BattleNotifyGateway notifyGateway,
        BattleLifecycleAccess lifecycle, BattlePlayerIntentLookup intent,
        BattleIdentityAccess identity,
        BattleNotifyService notifyService,
        BattleSpawnSystem spawnSystem) {
        this.unitSpace = unitSpace;
        this.guideAccess = guideAccess;
        this.notifyGateway = notifyGateway;
        this.lifecycle = lifecycle;
        this.intent = intent;
        this.identity = identity;
        this.notifyService = notifyService;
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
        stats.setKills(stats.getKills() + 1);
    }

    /** 记录一次死亡。 */
    public void recordDeath(BattleUserInfo stats) {
        stats.setDeaths(stats.getDeaths() + 1);
    }

    /** 记录一次助攻。 */
    public void recordAssist(BattleUserInfo stats) {
        stats.setAssists(stats.getAssists() + 1);
    }

    /** 记录一次摧毁建筑。 */
    public void recordDestroyBuilding(BattleUserInfo stats) {
        stats.setDestroyBuildingCount(stats.getDestroyBuildingCount() + 1);
    }

    /** 记录一次最后一击。 */
    public void recordLastHit(BattleUserInfo stats) {
        stats.setLastHitCount(stats.getLastHitCount() + 1);
    }

    public GameUnitListener createListener(long objGuid) {
        return new UnitBroadcastListener(objGuid);
    }

    private final class UnitBroadcastListener implements GameUnitListener {

        private final long objGuid;

        private UnitBroadcastListener(long objGuid) {
            this.objGuid = objGuid;
        }

        @Override
        public void onDamageTaken(GameUnit unit, int damage) {
            if (unit == null || unitSpace == null) {
                return;
            }
            int currentHealth = Math.max(0, unit.getCurrentHealth());
            syncPlayerHealth(unit, currentHealth);
            sendHpChangeViaAllWatcher(unit, currentHealth, unit.getLastHpChangeReason());
        }

        @Override
        public void onHealthRestored(GameUnit unit, int amount) {
            if (unit == null || unitSpace == null) {
                return;
            }
            int currentHealth = Math.max(0, unit.getCurrentHealth());
            syncPlayerHealth(unit, currentHealth);
            sendHpChangeViaAllWatcher(unit, currentHealth, unit.getLastHpChangeReason());
        }

        @Override
        public void onManaRestored(GameUnit unit, int amount) {
            if (unit == null || unitSpace == null) {
                return;
            }
            sendMpChangeViaAllWatcher(unit, unit.getCurrentMana(), unit.getLastMpChangeReason());
        }

        @Override
        public void onDead(GameUnit unit, GameUnit killer) {
            if (unit == null) {
                return;
            }

            syncPlayerDeath(unit);
            if (unit instanceof Hero hero) {
                guideAccess.onGuideHeroDead(unit.getObjectId());
                notifyService.notifyHeroRebornTimes(hero.getUserId(), hero, 0, true);
            } else if (unit instanceof NPC npc) {

                handleNpcDead(npc, killer);
            }

            notifyService.broadcastHpChange(objGuid, 0, unit.getLastHpChangeReason());

        }

        @Override
        public void onRevived(GameUnit unit) {
            if (unit == null) {
                return;
            }
            GameUnitUtils.getBehaviorAccess(unit).clearRecentDamageTakenRecords(unit);
            int currentHealth = Math.max(0, unit.getCurrentHealth());
            int currentMana = unit.getCurrentMana();
            syncPlayerRevive(unit, currentHealth);
            notifyService.broadcastHpChange(objGuid, currentHealth, unit.getLastHpChangeReason());
            notifyService.broadcastMpChange(objGuid, currentMana, unit.getLastMpChangeReason());
        }

        @Override
        public void onMoved(GameUnit unit) {
            // 移动同步由 tick 统一处理
        }

        @Override
        public void onKillAchieved(GameUnit attacker, GameUnit victim) {
            syncPlayerKill(attacker, victim);
            syncPlayerAssist(attacker, victim);
        }

        private void sendHpChangeViaAllWatcher(GameUnit unit, int hp, GSToGC.HPMPChangeReason reason) {
            // 对齐 C++ SSGUParameterMgr::SynHP：构建 HPChange 后调用 SendMsgToAllWatcher
            GSToGC.HPChange msg = GSToGC.HPChange.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyHPChange)
                .setGuid(unit.getObjectId())
                .setHp(hp)
                .setReason(reason != null ? reason : GSToGC.HPMPChangeReason.NormalHurt)
                .build();
            notifyGateway.sendMsgToAllWatcher(objGuid, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyHPChange_VALUE);
        }

        private void sendMpChangeViaAllWatcher(GameUnit unit, int mp, GSToGC.HPMPChangeReason reason) {
            // 对齐 C++ SSGUParameterMgr::SynMP：构建 MpChange 后调用 SendMsgToAllWatcher
            GSToGC.MpChange msg = GSToGC.MpChange.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyMPChange)
                .setGuid(unit.getObjectId())
                .setMp(mp)
                .setReason(reason != null ? reason : GSToGC.HPMPChangeReason.SkillConsume)
                .build();
            notifyGateway.sendMsgToAllWatcher(objGuid, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyMPChange_VALUE);
        }

        private void handleNpcDead(NPC npc, GameUnit killer) {
            // 基地被摧毁：对齐 C++ SSNPC::BeginAction_Dead -> CSSBattle::CheckBattleFinish
            // （SSNPC.cpp:391 / SSBattle_Func.cpp:314-330）。命中则以摧毁者阵营结束战斗。
            BattleFinishRulesService finishRules = lifecycle.getFinishRules();
            if (finishRules != null && npc.isBaseBuilding()) {
                int winnerCamp = finishRules.checkBaseDestroyed(identity, npc, killer);
                mapNpcManager.doNpcBuildDead(npc, killer);
                if (winnerCamp > 0) {
                    lifecycle.requestBattleFinish(winnerCamp, "baseDestroyed:camp=" + winnerCamp);
                }
                return;
            }
            if (npc.getBelongAltar() > 0) {
                spawnSystem.onAltarBornSoldierDead(npc);
                // 对齐 C++ `DoNPCBuildDead()`：祭坛兵死亡，更新祭坛出兵数量
                if (mapNpcManager != null) {
                    mapNpcManager.doNpcBuildDead(npc, null);
                }
                return;
            }
            if (npc.isAltarBuildingForIcon()) {
                spawnSystem.removeAltarBornSoldierState((int) npc.getObjectId());
                // 对齐 C++ `DoNPCBuildDead()`：祭坛本身死亡，清理祭坛信息
                if (mapNpcManager != null) {
                    mapNpcManager.doNpcBuildDead(npc, null);
                }
                return;
            }
            if (npc.getObjectType() == GameObjectType.MONSTER) {
                // 对齐 C++ `DoWildMonsterDead`：清理点位存活怪并刷新下一次出生时间。
                spawnSystem.onWildMonsterDead(npc);
            }
        }

        private void syncPlayerHealth(GameUnit unit, int currentHealth) {
            BattleUserInfo playerStats = resolvePlayerBattleStats(unit);
            if (playerStats == null) {
                return;
            }
            playerStats.setCurrentHealth(currentHealth);
            playerStats.setAlive(!unit.isDead() && currentHealth > 0);
        }

        private void syncPlayerDeath(GameUnit unit) {
            BattleUserInfo playerStats = resolvePlayerBattleStats(unit);
            if (playerStats == null) {
                return;
            }
            playerStats.setCurrentHealth(0);
            playerStats.setAlive(false);
            recordDeath(playerStats);
        }

        private void syncPlayerRevive(GameUnit unit, int currentHealth) {
            BattleUserInfo playerStats = resolvePlayerBattleStats(unit);
            if (playerStats == null) {
                return;
            }
            playerStats.setCurrentHealth(currentHealth);
            playerStats.setAlive(currentHealth > 0 && !unit.isDead());
        }

        private void syncPlayerKill(GameUnit attacker, GameUnit victim) {
            BattleUserInfo playerStats = resolvePlayerBattleStats(attacker);
            if (playerStats == null || victim == null) {
                return;
            }
            if (victim instanceof Hero) {
                recordKill(playerStats);
                return;
            }
            if (!(victim instanceof NPC npc)) {
                return;
            }
            if (isDestroyBuildingTarget(npc)) {
                recordDestroyBuilding(playerStats);
                return;
            }
            if (shouldCountLastHit(npc)) {
                recordLastHit(playerStats);
            }
        }

        private boolean isDestroyBuildingTarget(NPC npc) {
            return npc != null && npc.getObjectType() == GameObjectType.BUILDING;
        }

        private boolean shouldCountLastHit(NPC npc) {
            if (npc == null || npc.getObjectType() == GameObjectType.BUILDING) {
                return false;
            }
            GameObjectCamp camp = npc.getCamp();
            // 对齐 C++：野怪为 eGOCamp_AllEnemy(-1)（SSBattle_Scene.cpp:350），ALL_PEACE 对应原 NEUTRAL
            return camp != null && camp != GameObjectCamp.ALL_ENEMY && camp != GameObjectCamp.ALL_PEACE;
        }

        private void syncPlayerAssist(GameUnit attacker, GameUnit victim) {

            if (victim == null) {
                return;
            }

            long killerHeroObjGuid = resolveAssistHeroObjGuid(attacker);
            Set<Long> assistHeroObjGuids = new LinkedHashSet<>();
            for (Long attackerObjGuid : GameUnitUtils.getBehaviorAccess(victim)
                .getRecentAttackerObjGuidsForAssist(victim, ASSIST_WINDOW_MILLIS, System.currentTimeMillis())) {
                long assistHeroObjGuid = resolveAssistHeroObjGuid(attackerObjGuid != null ? attackerObjGuid : 0L);
                if (assistHeroObjGuid <= 0L
                    || assistHeroObjGuid == killerHeroObjGuid
                    || assistHeroObjGuid == victim.getObjectId()) {
                    continue;
                }
                assistHeroObjGuids.add(assistHeroObjGuid);
            }

            for (Long assistHeroObjGuid : assistHeroObjGuids) {
                lifecycle.addHeroAssist(assistHeroObjGuid);
            }
            GameUnitUtils.getBehaviorAccess(victim).clearRecentDamageTakenRecords(victim);
        }

        private long resolveAssistHeroObjGuid(long sourceObjGuid) {
            if (sourceObjGuid <= 0) {
                return 0L;
            }
            GameUnit sourceUnit = unitSpace.getUnit(sourceObjGuid);
            return resolveAssistHeroObjGuid(sourceUnit);
        }

        private long resolveAssistHeroObjGuid(GameUnit sourceUnit) {
            if (sourceUnit == null) {
                return 0L;
            }
            if (sourceUnit instanceof Hero) {
                return sourceUnit.getObjectId();
            }
            long masterGuid = sourceUnit.getMasterGuid();
            if (masterGuid <= 0) {
                return 0L;
            }
            GameUnit masterUnit = unitSpace.getUnit(masterGuid);
            return masterUnit instanceof Hero ? masterUnit.getObjectId() : 0L;
        }

        private BattleUserInfo resolvePlayerBattleStats(GameUnit unit) {

            if (unit == null) {
                return null;
            }
            Long playerGuid = intent.resolvePlayerGuidByHeroObjGuid(unit.getObjectId());
            if (playerGuid == null || playerGuid <= 0) {
                return null;
            }
            return playerBattleStatsProvider.apply(playerGuid);
        }
    }
}
