package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("BattleSession：重连世界恢复")
class BattleSessionReconnectWorldSnapshotsTest {

    @Test
    @DisplayName("应重放 self GOAppear、死亡回生时间与私有快照")
    void shouldReplayWorldAndPrivateSnapshotsOnReconnect() {
        long battleId = 9501L;
        long playerGuid = 2001L;
        long heroObjGuid = 3001L;

        BattleSession session = new BattleSession(battleId, "reconnect-world");
        List<Integer> sentMsgIds = new ArrayList<>();
        session.setBattleUnicastOutbound((guid, otherMsgId, payload) -> {
            if (guid == playerGuid) {
                sentMsgIds.add(otherMsgId);
            }
            return true;
        });

        Hero hero = new Hero(heroObjGuid, playerGuid, 10001, "hero", "alice", GameObjectCamp.RED, 1000, 100);
        hero.setPosition(new Position(0, 0, 0));
        hero.die();
        hero.beginReliving(System.currentTimeMillis() + 5_000L);

        session.registerUnit(hero);
        session.bindPlayerHeroObjGuid(playerGuid, heroObjGuid);

        session.sendReconnectWorldSnapshots(playerGuid);
        sentMsgIds.clear();

        session.sendReconnectWorldSnapshots(playerGuid);

        assertTrue(sentMsgIds.contains(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectAppear_VALUE));
        assertTrue(sentMsgIds.contains(GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroInfo_VALUE));

        assertTrue(sentMsgIds.contains(GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroRebornTimes_VALUE));
        assertTrue(sentMsgIds.contains(GSToGC.MsgID.eMsgToGCFromGS_NotifyGoodsInf_VALUE));

        assertTrue(sentMsgIds.contains(GSToGC.MsgID.eMsgToGCFromGS_NotifyFuryValue_VALUE));
        assertTrue(sentMsgIds.contains(GSToGC.MsgID.eMsgToGCFromGS_NotifyFuryState_VALUE));
        assertTrue(sentMsgIds.contains(GSToGC.MsgID.eMsgToGCFromGS_NotifyAbsorbMonsterResult_VALUE));
    }
}
