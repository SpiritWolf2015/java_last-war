package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;

@DisplayName("ForceMove 下行协议：无 AOI 时回退 battle 广播")
class ForceMoveNotifyFallbackTest {

    @Test
    @DisplayName("Start/Stop/Teleport：在 sightSystem 为空时仍可通过 battleOutbound 广播")
    void shouldFallbackToBattleBroadcastWhenNoSightSystem() {
        BattleSession session = BattleSessions.create(1L, "force-move-notify-test");

        List<GSToGC.NotifySkillModelStartForceMove> startMsgs = new ArrayList<>();
        List<GSToGC.NotifySkillModelStartForceMoveStop> stopMsgs = new ArrayList<>();
        List<GSToGC.NotifySkillModelStartForceMoveTeleport> tpMsgs = new ArrayList<>();

        session.setBattleOutbound((battleId, msg, otherMsgId) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartForceMove_VALUE
                && msg instanceof GSToGC.NotifySkillModelStartForceMove m) {
                startMsgs.add(m);
                return;
            }
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartForceMoveStop_VALUE
                && msg instanceof GSToGC.NotifySkillModelStartForceMoveStop m) {
                stopMsgs.add(m);
                return;
            }
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartForceMoveTeleport_VALUE
                && msg instanceof GSToGC.NotifySkillModelStartForceMoveTeleport m) {
                tpMsgs.add(m);
            }
        });

        long guid = 30001L;
        int effectId = 91001;

        Position begin = new Position(10, 0, 20);
        Vector3 dir = new Vector3(1, 0, 0);

        session.getCapabilityBundle().notifySkillModelStartForceMove(guid, effectId, begin, dir, 123);
        session.getCapabilityBundle().notifySkillModelStartForceMoveStop(guid, effectId, new Position(11, 0, 21));
        session.getCapabilityBundle().notifySkillModelStartForceMoveTeleport(guid, effectId, begin, dir,
            new Position(100, 0, 200));

        assertEquals(1, startMsgs.size());
        assertEquals(1, stopMsgs.size());
        assertEquals(1, tpMsgs.size());

        GSToGC.NotifySkillModelStartForceMove sm = startMsgs.get(0);

        assertEquals(guid, sm.getGuid());
        assertEquals(effectId, sm.getEffectid());
        assertEquals(123, sm.getSpeed());
        assertEquals(10, sm.getPod().getX());
        assertEquals(20, sm.getPod().getZ());

        GSToGC.NotifySkillModelStartForceMoveStop st = stopMsgs.get(0);

        assertEquals(guid, st.getGuid());
        assertEquals(effectId, st.getEffectid());
        assertEquals(11, st.getPos().getX());
        assertEquals(21, st.getPos().getZ());

        GSToGC.NotifySkillModelStartForceMoveTeleport tm = tpMsgs.get(0);

        assertEquals(guid, tm.getGuid());
        assertEquals(effectId, tm.getEffectid());
        assertEquals(10, tm.getBeginpos().getX());
        assertEquals(20, tm.getBeginpos().getZ());
        assertEquals(100, tm.getTarpos().getX());
        assertEquals(200, tm.getTarpos().getZ());
    }
}
