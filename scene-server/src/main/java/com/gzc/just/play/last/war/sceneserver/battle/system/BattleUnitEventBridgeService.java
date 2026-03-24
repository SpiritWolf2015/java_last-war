package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;


import java.util.function.LongFunction;

/**
 * 战斗单位事件桥：承接 GameUnitListener 事件与 battle 内副作用编排。
 * <p>
 * 当前统一收口：
 * - HP/MP 变化广播
 * - BattleUserInfo 的血量/存活/击杀/死亡统计回写
 * - 死亡后的引导规则回写
 * - 祭坛兵 / 祭坛建筑 / 野怪死亡后的 spawn 运行态回写
 */
public class BattleUnitEventBridgeService {

    private static final LongFunction<BattleUserInfo> EMPTY_PLAYER_BATTLE_STATS_PROVIDER = ignored -> null;

    private final BattleSession session;
    private final BattleNotifyService notifyService;
    private final BattleSpawnSystem spawnSystem;
    private LongFunction<BattleUserInfo> playerBattleStatsProvider = EMPTY_PLAYER_BATTLE_STATS_PROVIDER;

    public BattleUnitEventBridgeService(BattleSession session,
                                        BattleNotifyService notifyService,
                                        BattleSpawnSystem spawnSystem) {
        this.session = session;
        this.notifyService = notifyService;
        this.spawnSystem = spawnSystem;
    }

    public void setPlayerBattleStatsProvider(LongFunction<BattleUserInfo> playerBattleStatsProvider) {
        this.playerBattleStatsProvider = playerBattleStatsProvider != null
                ? playerBattleStatsProvider
                : EMPTY_PLAYER_BATTLE_STATS_PROVIDER;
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
            if (unit == null) {
                return;
            }
            int currentHealth = Math.max(0, unit.getCurrentHealth());
            syncPlayerHealth(unit, currentHealth);
            notifyService.broadcastHpChange(objGuid, currentHealth, unit.getLastHpChangeReason());
        }

        @Override
        public void onHealthRestored(GameUnit unit, int amount) {
            if (unit == null) {
                return;
            }
            int currentHealth = Math.max(0, unit.getCurrentHealth());
            syncPlayerHealth(unit, currentHealth);
            notifyService.broadcastHpChange(objGuid, currentHealth, unit.getLastHpChangeReason());
        }

        @Override
        public void onManaRestored(GameUnit unit, int amount) {
            if (unit == null) {
                return;
            }
            notifyService.broadcastMpChange(objGuid, unit.getCurrentMana(), unit.getLastMpChangeReason());
        }

        @Override
        public void onDead(GameUnit unit) {
            if (unit == null) {
                return;
            }

            syncPlayerDeath(unit);
            if (unit instanceof Hero hero) {
                session.onGuideHeroDead(unit.getObjectId());
                notifyService.notifyHeroRebornTimes(hero.getUserId(), hero, 0, true);
            } else if (unit instanceof NPC npc) {

                handleNpcDead(npc);
            }

            notifyService.broadcastHpChange(objGuid, 0, unit.getLastHpChangeReason());

        }

        @Override
        public void onRevived(GameUnit unit) {
            if (unit == null) {
                return;
            }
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
            syncPlayerKill(attacker);
        }

        private void handleNpcDead(NPC npc) {
            if (npc.getBelongAltar() > 0) {
                spawnSystem.onAltarBornSoldierDead(npc);
                return;
            }
            if (npc.isAltarBuildingForIcon()) {
                spawnSystem.removeAltarBornSoldierState((int) npc.getObjectId());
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
            playerStats.addDeath();
        }

        private void syncPlayerRevive(GameUnit unit, int currentHealth) {
            BattleUserInfo playerStats = resolvePlayerBattleStats(unit);
            if (playerStats == null) {
                return;
            }
            playerStats.setCurrentHealth(currentHealth);
            playerStats.setAlive(currentHealth > 0 && !unit.isDead());
        }

        private void syncPlayerKill(GameUnit attacker) {
            BattleUserInfo playerStats = resolvePlayerBattleStats(attacker);
            if (playerStats == null) {
                return;
            }
            playerStats.addKill();
        }

        private BattleUserInfo resolvePlayerBattleStats(GameUnit unit) {
            if (unit == null) {
                return null;
            }
            Long playerGuid = session.resolvePlayerGuidByHeroObjGuid(unit.getObjectId());
            if (playerGuid == null || playerGuid <= 0) {
                return null;
            }
            return playerBattleStatsProvider.apply(playerGuid);
        }
    }
}
