package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/**
 * 战斗单位事件桥：承接 GameUnitListener 事件与 battle 内副作用编排。
 * <p>
 * 当前统一收口：
 * - HP/MP 变化广播
 * - 死亡后的引导规则回写
 * - 祭坛兵 / 祭坛建筑 / 野怪死亡后的 spawn 运行态回写
 */
public class BattleUnitEventBridgeService {

    private final BattleSession session;
    private final BattleNotifyService notifyService;
    private final BattleSpawnSystem spawnSystem;

    public BattleUnitEventBridgeService(BattleSession session,
                                        BattleNotifyService notifyService,
                                        BattleSpawnSystem spawnSystem) {
        this.session = session;
        this.notifyService = notifyService;
        this.spawnSystem = spawnSystem;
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
            notifyService.broadcastHpChange(objGuid, unit.getCurrentHealth(), unit.getLastHpChangeReason());
        }

        @Override
        public void onHealthRestored(GameUnit unit, int amount) {
            if (unit == null) {
                return;
            }
            notifyService.broadcastHpChange(objGuid, unit.getCurrentHealth(), unit.getLastHpChangeReason());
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

            if (unit.isHero()) {
                GuideBattleEventRule rule = session.getGuideBattleEventRuleIfPresent();
                if (rule != null) {
                    rule.onHeroDead(unit.getObjectId());
                }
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
            notifyService.broadcastHpChange(objGuid, unit.getCurrentHealth(), unit.getLastHpChangeReason());
            notifyService.broadcastMpChange(objGuid, unit.getCurrentMana(), unit.getLastMpChangeReason());
        }

        @Override
        public void onMoved(GameUnit unit) {
            // 移动同步由 tick 统一处理
        }

        @Override
        public void onKillAchieved(GameUnit attacker, GameUnit victim) {
            // 当前阶段不需要额外广播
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
    }
}
