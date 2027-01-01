package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;

@DisplayName("BattleSession：重连世界恢复")
class BattleSessionReconnectWorldSnapshotsTest {

    @Test
    @DisplayName("应重放世界/私有快照，并在已解锁冲线时补 BattleSpanTime 与英雄榜")
    void shouldReplayWorldPrivateSnapshotsAndHeroBroadcastOnReconnect() {
        long battleId = 9501L;
        long playerGuid = 2001L;
        long heroObjGuid = 3001L;

        BattleSession session = BattleSessions.create(battleId, "reconnect-world");
        List<Integer> unicastMsgIds = new ArrayList<>();
        List<Integer> broadcastMsgIds = new ArrayList<>();
        List<GSToGC.BroadcastBattleHeroInfo> heroBroadcasts = new ArrayList<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (guid == playerGuid) {
                unicastMsgIds.add(otherMsgId);
            }
            return true;
        });
        session.setBattleOutbound((id, msg, otherMsgId) -> {
            broadcastMsgIds.add(otherMsgId);
            if (msg instanceof GSToGC.BroadcastBattleHeroInfo heroInfo) {
                heroBroadcasts.add(heroInfo);
            }
        });

        BattleUserInfo playerStats = new BattleUserInfo();
        playerStats.setUserId(playerGuid);
        playerStats.setNickname("alice");
        BattleUserInfoServices.SERVICE.setPosition(playerStats, 1);
        playerStats.setCharacterTypeId(10001);
        playerStats.setAssists(2);

        session.setPlayerBattleStatsProvider(guid -> guid == playerGuid ? playerStats : null);

        session.getCapabilityBundle().setBattleRushDelayMillis(0L);
        session.addPlayer(playerGuid, "alice");
        session.addPlayer(2002L, "bob");
        session.startBattle();

        Hero hero = new Hero(heroObjGuid, playerGuid, 10001, "hero", "alice", GameObjectCamp.CAMP_1, 1000, 100);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));
        QuerySupport.unitQuery().getCombatAccess(hero).die(hero);
        session.getCapabilityBundle().beginReliving(hero, System.currentTimeMillis() + 5_000L);

        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroObjGuid);

        session.getCapabilityBundle().sendReconnectWorldSnapshots(playerGuid);
        unicastMsgIds.clear();
        broadcastMsgIds.clear();
        heroBroadcasts.clear();

        session.getCapabilityBundle().sendReconnectWorldSnapshots(playerGuid);

        assertTrue(unicastMsgIds.contains(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleSpanTime_VALUE));
        assertTrue(unicastMsgIds.contains(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE));
        assertTrue(unicastMsgIds.contains(GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroInfo_VALUE));
        assertTrue(unicastMsgIds.contains(GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroRebornTimes_VALUE));
        assertTrue(unicastMsgIds.contains(GSToGC.MsgID.eMsgToGCFromGS_NotifyGoodsInf_VALUE));
        assertTrue(unicastMsgIds.contains(GSToGC.MsgID.eMsgToGCFromGS_NotifyFuryValue_VALUE));
        assertTrue(unicastMsgIds.contains(GSToGC.MsgID.eMsgToGCFromGS_NotifyFuryState_VALUE));
        assertTrue(unicastMsgIds.contains(GSToGC.MsgID.eMsgToGCFromGS_NotifyAbsorbMonsterResult_VALUE));
        assertTrue(broadcastMsgIds.contains(GSToGC.MsgID.eMsgToGCFromGS_BroadcastBattleHeroInfo_VALUE));
        assertFalse(heroBroadcasts.isEmpty());
        assertEquals(2, heroBroadcasts.get(heroBroadcasts.size() - 1).getHeroinfo(0).getAssist());
    }

    @Test
    @DisplayName("应在冲线未解锁时补 BattleDelayTime")
    void shouldSendBattleDelayTimeWhenRushNpcNotYetUnlockedOnReconnect() {
        long battleId = 9502L;
        long playerGuid = 2101L;
        long heroObjGuid = 3101L;

        BattleSession session = BattleSessions.create(battleId, "reconnect-delay");
        List<Integer> unicastMsgIds = new ArrayList<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (guid == playerGuid) {
                unicastMsgIds.add(otherMsgId);
            }
            return true;
        });

        session.getCapabilityBundle().setBattleRushDelayMillis(30_000L);
        session.addPlayer(playerGuid, "alice");
        session.addPlayer(2102L, "bob");
        session.startBattle();

        Hero hero = new Hero(heroObjGuid, playerGuid, 10002, "hero", "alice", GameObjectCamp.CAMP_1, 1000, 100);
        new GameObjectService(new ProcessGameObjectQueryDao(), new GameObjectWriteDao(),
            BattleValueFactoryServices.DAO).setPosition(hero,
            new Position(0, 0, 0));
        session.getCapabilityBundle().registerUnit(hero);
        session.getCapabilityBundle().bindPlayerHeroObjGuid(playerGuid, heroObjGuid);

        session.getCapabilityBundle().sendReconnectWorldSnapshots(playerGuid);

        assertTrue(unicastMsgIds.contains(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleDelayTime_VALUE));
        assertFalse(unicastMsgIds.contains(GSToGC.MsgID.eMsgToGCFromGS_NotifyBattleSpanTime_VALUE));
    }
}
