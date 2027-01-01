package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;

@DisplayName("ForceMove 协议边界：起步遇阻不发 Stop（对齐 C++）")
class ForceMoveStopOnBlockedTest {

    static class TestGameUnit extends GameUnit {
        public TestGameUnit(long objectId) {
            super(objectId, GameObjectType.HERO, GameObjectCamp.CAMP_1, 1000, 200, 10, 10, 10);
        }

    }

    @Test
    void forceMove_shouldNotSendStopWhenBlockedImmediately() {

        // 3x1 地图：阻挡中间格 (1,0)
        int w = 3;
        int h = 1;
        List<Boolean> blocked = new ArrayList<>(Collections.nCopies(w * h, Boolean.FALSE));
        blocked.set(1, Boolean.TRUE);
        GridNavMap map = new GridNavMap(0.0, 0.0, 1.0, w, h, blocked, null);

        BattleSession session = BattleSessions.create(8001L, "force-move-stop-blocked");
        session.setNavMap(map);

        List<GSToGC.NotifySkillModelStartForceMoveStop> stopMsgs = new ArrayList<>();
        session.setBattleOutbound((battleId, msg, otherMsgId) -> {
            if (otherMsgId == GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelStartForceMoveStop_VALUE
                && msg instanceof GSToGC.NotifySkillModelStartForceMoveStop m) {
                stopMsgs.add(m);
            }
        });

        TestGameUnit u = new TestGameUnit(8001001L);
        QuerySupport.unitQuery().getCombatAccess(u).initialize(u);
        u.setVisible(true);
        u.setActive(true);
        u.setPosX(0.5);
        u.setPosZ(0.5);
        new GameUnitWriteDao(new SkillStateAccessImpl()).setNavMap(u, map);

        session.getCapabilityBundle().registerUnit(u);
        try {
            int effectId = 91002;
            QuerySupport.unitQuery().getMovementAccess(u)
                .startForceMove(u, effectId, new Vector3(1, 0, 0), 10.0, 1000, true, null);

            // 起步 100ms 预测就会进入阻挡格：对齐 C++，视为未启动成功，不下发 StopForceMove。
            assertEquals(0, stopMsgs.size());
            assertFalse(QuerySupport.unitQuery().isMoving(u));

        } finally {
            session.getCapabilityBundle().unregisterUnit(u.getObjectId(), "test-cleanup");
        }
    }
}
