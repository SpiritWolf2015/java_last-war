package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.LinkedHashSet;
import java.util.Set;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.finish.BattleFinishRulesService;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.world.NpcAccess;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitListener;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/** UnitBroadcastListener：由 BattleUnitEventBridgeService 拆出的顶层监听器。 */
public class UnitBroadcastListener implements GameUnitListener {

    /** NPC 就近业务规则窄接口，由编译期图注入。 */
    private final NpcAccess npcAccess;

    private final BattleUnitAccessFallbackService accessFallback;

        private final BattleUnitEventBridgeService owner;

    private final long objGuid;

    public UnitBroadcastListener(BattleUnitEventBridgeService owner, long objGuid,
        BattleUnitAccessFallbackService accessFallback, NpcAccess npcAccess) {
        this.npcAccess = npcAccess;
        this.accessFallback = accessFallback;
        this.owner = owner;
        this.objGuid = objGuid;
    }

    @Override
    public void onDamageTaken(GameUnit unit, int damage) {
        if (unit == null || owner.unitSpace == null) {
            return;
        }
        int currentHealth = Math.max(0, unit.getCurrentHealth());
        syncPlayerHealth(unit, currentHealth);
        sendHpChangeViaAllWatcher(unit, currentHealth, unit.getLastHpChangeReason());
    }

    @Override
    public void onHealthRestored(GameUnit unit, int amount) {
        if (unit == null || owner.unitSpace == null) {
            return;
        }
        int currentHealth = Math.max(0, unit.getCurrentHealth());
        syncPlayerHealth(unit, currentHealth);
        sendHpChangeViaAllWatcher(unit, currentHealth, unit.getLastHpChangeReason());
    }

    @Override
    public void onManaRestored(GameUnit unit, int amount) {
        if (unit == null || owner.unitSpace == null) {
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
        owner.guideKillNotify.onUnitDead(unit, killer);
        if (unit instanceof Hero hero) {
            owner.guideAccess.onGuideHeroDead(unit.getObjectId());
            owner.notifyService.notifyHeroRebornTimes(hero.getUserId(), hero, 0, true);
            // 对齐 C++ SSHero.cpp:1982-1994：死亡时 BroadMsgToGC(CurDeadTimes)
            notifyHeroDeadTimes(unit, killer);
        } else if (unit instanceof NPC npc) {

            handleNpcDead(npc, killer);
        }

        owner.notifyService.broadcastHpChange(objGuid, 0, unit.getLastHpChangeReason());

    }

    @Override
    public void onRevived(GameUnit unit) {
        if (unit == null) {
            return;
        }
        accessFallback.getBehaviorAccess(unit).clearRecentDamageTakenRecords(unit);
        int currentHealth = Math.max(0, unit.getCurrentHealth());
        int currentMana = unit.getCurrentMana();
        syncPlayerRevive(unit, currentHealth);
        owner.notifyService.broadcastHpChange(objGuid, currentHealth, unit.getLastHpChangeReason());
        owner.notifyService.broadcastMpChange(objGuid, currentMana, unit.getLastMpChangeReason());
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
        owner.notifyGateway.sendMsgToAllWatcher(objGuid, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyHPChange_VALUE);
    }

    private void sendMpChangeViaAllWatcher(GameUnit unit, int mp, GSToGC.HPMPChangeReason reason) {
        // 对齐 C++ SSGUParameterMgr::SynMP：构建 MpChange 后调用 SendMsgToAllWatcher
        GSToGC.MpChange msg = GSToGC.MpChange.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyMPChange)
            .setGuid(unit.getObjectId())
            .setMp(mp)
            .setReason(reason != null ? reason : GSToGC.HPMPChangeReason.SkillConsume)
            .build();
        owner.notifyGateway.sendMsgToAllWatcher(objGuid, msg, GSToGC.MsgID.eMsgToGCFromGS_NotifyMPChange_VALUE);
    }

    private void handleNpcDead(NPC npc, GameUnit killer) {
        // 基地被摧毁：对齐 C++ SSNPC::BeginAction_Dead -> CSSBattle::CheckBattleFinish
        // （SSNPC.cpp:391 / SSBattle_Func.cpp:314-330）。命中则以摧毁者阵营结束战斗。
        BattleFinishRulesService finishRules = owner.lifecycle.getFinishRules();
        if (finishRules != null && npcAccess.isBaseBuilding(npc)) {
            int winnerCamp = finishRules.checkBaseDestroyed(owner.identity, npc, killer);
            owner.mapNpcManager.doNpcBuildDead(npc, killer);
            if (winnerCamp > 0) {
                owner.lifecycle.requestBattleFinish(winnerCamp, "baseDestroyed:camp=" + winnerCamp);
            }
            return;
        }
        if (npc.getBelongAltar() > 0) {
            owner.spawnSystem.onAltarBornSoldierDead(npc);
            // 对齐 C++ `DoNPCBuildDead()`：祭坛兵死亡，更新祭坛出兵数量
            if (owner.mapNpcManager != null) {
                owner.mapNpcManager.doNpcBuildDead(npc, null);
            }
            return;
        }
        if (npcAccess.isAltarBuildingForIcon(npc)) {
            owner.spawnSystem.removeAltarBornSoldierState((int) npc.getObjectId());
            // 对齐 C++ `DoNPCBuildDead()`：祭坛本身死亡，清理祭坛信息
            if (owner.mapNpcManager != null) {
                owner.mapNpcManager.doNpcBuildDead(npc, null);
            }
            return;
        }
        if (npc.getObjectType() == GameObjectType.MONSTER) {
            // 对齐 C++ `DoWildMonsterDead`：清理点位存活怪并刷新下一次出生时间。
            owner.spawnSystem.onWildMonsterDead(npc);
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
        owner.recordDeath(playerStats);
    }

    private void notifyHeroDeadTimes(GameUnit deadHero, GameUnit killer) {
        BattleUserInfo playerStats = resolvePlayerBattleStats(deadHero);
        if (playerStats == null) {
            return;
        }
        // 对齐 C++ pReasonHero（SSHero.cpp:1940-1950）：killer 是召唤物时归到父英雄
        long reasonHeroObjGuid = killer != null ? resolveAssistHeroObjGuid(killer) : 0L;
        int killerCamp = 0;
        if (reasonHeroObjGuid > 0) {
            GameUnit reasonHero = owner.unitSpace.getUnit(reasonHeroObjGuid);
            if (reasonHero != null && reasonHero.getCamp() != null) {
                killerCamp = reasonHero.getCamp().getCode();
            }
        } else if (killer != null && killer.getCamp() != null) {
            killerCamp = killer.getCamp().getCode();
        }
        int camp = deadHero.getCamp() != null ? deadHero.getCamp().getCode() : 0;
        owner.notifyService.notifyCurDeadTimes(deadHero.getObjectId(), playerStats.getDeaths(),
            killerCamp, camp, reasonHeroObjGuid);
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
            owner.recordKill(playerStats);
            // 对齐 C++ SSHero.cpp:1957 -> SSGameUnit.cpp:530-543：BroadMsgToGC(HeroKills)，
            // guid 用父英雄 objguid（召唤物击杀也归到英雄），kills 为累加后的击杀数
            long killerHeroObjGuid = resolveAssistHeroObjGuid(attacker);
            if (killerHeroObjGuid <= 0) {
                killerHeroObjGuid = attacker.getObjectId();
            }
            owner.notifyService.notifyHeroKills(killerHeroObjGuid, playerStats.getKills());
            return;
        }
        if (!(victim instanceof NPC npc)) {
            return;
        }
        if (isDestroyBuildingTarget(npc)) {
            owner.recordDestroyBuilding(playerStats);
            return;
        }
        if (shouldCountLastHit(npc)) {
            owner.recordLastHit(playerStats);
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
        for (Long attackerObjGuid : accessFallback.getBehaviorAccess(victim)
            .getRecentAttackerObjGuidsForAssist(victim, BattleSystemConsts.ASSIST_WINDOW_MILLIS,
                System.currentTimeMillis())) {
            long assistHeroObjGuid = resolveAssistHeroObjGuid(attackerObjGuid != null ? attackerObjGuid : 0L);
            if (assistHeroObjGuid <= 0L
                || assistHeroObjGuid == killerHeroObjGuid
                || assistHeroObjGuid == victim.getObjectId()) {
                continue;
            }
            assistHeroObjGuids.add(assistHeroObjGuid);
        }

        for (Long assistHeroObjGuid : assistHeroObjGuids) {
            owner.lifecycle.addHeroAssist(assistHeroObjGuid);
        }
        accessFallback.getBehaviorAccess(victim).clearRecentDamageTakenRecords(victim);
    }

    private long resolveAssistHeroObjGuid(long sourceObjGuid) {
        if (sourceObjGuid <= 0) {
            return 0L;
        }
        GameUnit sourceUnit = owner.unitSpace.getUnit(sourceObjGuid);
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
        GameUnit masterUnit = owner.unitSpace.getUnit(masterGuid);
        return masterUnit instanceof Hero ? masterUnit.getObjectId() : 0L;
    }

    private BattleUserInfo resolvePlayerBattleStats(GameUnit unit) {

        if (unit == null) {
            return null;
        }
        Long playerGuid = owner.intent.resolvePlayerGuidByHeroObjGuid(unit.getObjectId());
        if (playerGuid == null || playerGuid <= 0) {
            return null;
        }
        return owner.playerBattleStatsProvider.apply(playerGuid);
    }
}
