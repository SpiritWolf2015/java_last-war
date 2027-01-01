package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.compat.ReflectionTestUtils;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePojoQueryDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.process.NpcService;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessNpcQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessPositionQueryDao;

@DisplayName("Guide ebornsolder 出兵链路")
class GuideBornSoldierSpawnTest {

    @Test
    @DisplayName("启用出兵后应按 bornSpaceTime 周期产出，并带占位路径")
    void shouldSpawnByBornSpaceTime() {
        BattleSession session = BattleSessions.create(7701L, "guide-born-cycle");
        session.setMapId(1000);
        session.getCapabilityBundle().enableGuideBornSoldierByStep(1000, 15002);

        long t0 = System.currentTimeMillis();
        ReflectionTestUtils.invokeMethod(session, "processGuideBornSoldier", t0);
        assertEquals(1, session.getCapabilityBundle().getAllUnits().size());

        GameUnit first = session.getCapabilityBundle().getAllUnits().iterator().next();
        NPC npc = assertInstanceOf(NPC.class, first);
        assertFalse(new NpcService(new BattlePojoQueryDao(), new ProcessNpcQueryDao(),
            new ProcessPositionQueryDao(), BattleValueFactoryServices.DAO).getOccupyPath(npc).isEmpty());
        assertTrue(QuerySupport.unitQuery().isMoving(npc));

        ReflectionTestUtils.invokeMethod(session, "processGuideBornSoldier", t0 + 1000);
        assertEquals(1, session.getCapabilityBundle().getAllUnits().size());

        ReflectionTestUtils.invokeMethod(session, "processGuideBornSoldier", t0 + 2001);
        assertEquals(2, session.getCapabilityBundle().getAllUnits().size());
    }

    @Test
    @DisplayName("野怪出兵应设置 WMBornPos/BelongPoint")
    void wildMonsterShouldSetBornPointAndBelongPoint() {
        BattleSession session = BattleSessions.create(7703L, "guide-born-wild");
        session.setMapId(1000);
        session.getCapabilityBundle().enableGuideBornSoldierByStep(1000, 15001);

        long t0 = System.currentTimeMillis();
        ReflectionTestUtils.invokeMethod(session, "processGuideBornSoldier", t0);
        assertEquals(1, session.getCapabilityBundle().getAllUnits().size());

        GameUnit first = session.getCapabilityBundle().getAllUnits().iterator().next();
        NPC npc = assertInstanceOf(NPC.class, first);
        assertEquals(GameObjectType.MONSTER, npc.getObjectType());
        assertEquals(21027, npc.getBelongPoint());
        assertEquals(npc.getPosX(),
                new NpcService(new BattlePojoQueryDao(),
            new ProcessNpcQueryDao(), new ProcessPositionQueryDao(),
                BattleValueFactoryServices.DAO).getWmBornPos(npc).getX(), 0.001);
        assertEquals(npc.getPosZ(),
                new NpcService(new BattlePojoQueryDao(),
            new ProcessNpcQueryDao(), new ProcessPositionQueryDao(),
                BattleValueFactoryServices.DAO).getWmBornPos(npc).getZ(), 0.001);
        assertEquals(1, session.getGuideWildMonsterAliveCount(21027));

        ReflectionTestUtils.invokeMethod(session, "processGuideBornSoldier", t0 + 5000);
        assertEquals(1, session.getCapabilityBundle().getAllUnits().size());

        QuerySupport.unitQuery().getCombatAccess(npc).die(npc);
        assertEquals(0, session.getGuideWildMonsterAliveCount(21027));
        long nextBornTime = session.getGuideWildMonsterNextBornTimeMillis(21027);
        assertTrue(nextBornTime > 0);

        ReflectionTestUtils.invokeMethod(session, "processGuideBornSoldier", nextBornTime - 1);
        assertEquals(1, session.getCapabilityBundle().getAllUnits().size());

        long forceDueTime = Math.max(nextBornTime + 1, System.currentTimeMillis() + 3_600_000L);
        for (int i = 0; i < 4 && session.getGuideWildMonsterAliveCount(21027) == 0; i++) {
            ReflectionTestUtils.invokeMethod(session, "processGuideBornSoldier", forceDueTime + i * 10_000L);
        }
        assertEquals(1, session.getGuideWildMonsterAliveCount(21027));

    }

    @Test
    @DisplayName("通用野怪刷新应复用同一统计与调度闭环")
    void commonWildMonsterShouldReuseUnifiedRuntime() {
        BattleSession session = BattleSessions.create(7704L, "common-wild");
        session.setMapId(1000);
        session.getCapabilityBundle().registerCommonWildMonsterSpawnPoint(
            31001,
            1,
            List.of(21027),
            1,
            false,
            new Position(2000, 0, 2000),
            new Vector3(1, 0, 0),
            2000);
        session.getCapabilityBundle().setCommonWildMonsterLevelDelay(1, 0);

        long t0 = System.currentTimeMillis();
        ReflectionTestUtils.invokeMethod(session, "processCommonWildMonsterBorn", t0);
        assertEquals(1, session.getCapabilityBundle().getAllUnits().size());
        assertEquals(1, session.getGuideWildMonsterAliveCount(31001));

        ReflectionTestUtils.invokeMethod(session, "processCommonWildMonsterBorn", t0 + 5000);
        assertEquals(1, session.getCapabilityBundle().getAllUnits().size());

        NPC npc = assertInstanceOf(NPC.class, session.getCapabilityBundle().getAllUnits().iterator().next());
        QuerySupport.unitQuery().getCombatAccess(npc).die(npc);
        assertEquals(0, session.getGuideWildMonsterAliveCount(31001));

        long nextBornTime = session.getGuideWildMonsterNextBornTimeMillis(31001);
        assertTrue(nextBornTime > 0);
        ReflectionTestUtils.invokeMethod(session, "processCommonWildMonsterBorn", nextBornTime - 1);
        assertEquals(0, session.getGuideWildMonsterAliveCount(31001));

        long forceDueTime = Math.max(nextBornTime + 1, System.currentTimeMillis() + 3_600_000L);
        for (int i = 0; i < 4 && session.getGuideWildMonsterAliveCount(31001) == 0; i++) {
            ReflectionTestUtils.invokeMethod(session, "processCommonWildMonsterBorn", forceDueTime + i * 10_000L);
        }
        assertEquals(1, session.getGuideWildMonsterAliveCount(31001));
    }

    @Test
    @DisplayName("nextstep/ecomptask 触发 closeborn 后应停止对应 step 出兵")
    void shouldStopSpawnWhenCloseStepTriggered() {

        BattleSession session = BattleSessions.create(7702L, "guide-born-stop");
        session.setMapId(1000);
        session.getCapabilityBundle().enableGuideBornSoldierByStep(1000, 15001);

        long t0 = System.currentTimeMillis();
        ReflectionTestUtils.invokeMethod(session, "processGuideBornSoldier", t0);
        assertEquals(1, session.getCapabilityBundle().getAllUnits().size());

        session.getCapabilityBundle().disableGuideBornSoldierByCloseStep(90013);
        ReflectionTestUtils.invokeMethod(session, "processGuideBornSoldier", t0 + 1001);
        assertEquals(1, session.getCapabilityBundle().getAllUnits().size());
    }
}
