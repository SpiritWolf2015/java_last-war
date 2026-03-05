package com.gzc.just.play.last.war.sceneserver.battle.manager;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("Guide ebornsolder 出兵链路")
class GuideBornSoldierSpawnTest {

    @Test
    @DisplayName("启用出兵后应按 bornSpaceTime 周期产出")
    void shouldSpawnByBornSpaceTime() {
        BattleSession session = new BattleSession(7701L, "guide-born-cycle");
        session.setMapId(1000);
        session.enableGuideBornSoldierByStep(1000, 15002);

        long t0 = System.currentTimeMillis();
        ReflectionTestUtils.invokeMethod(session, "processGuideBornSoldier", t0);
        assertEquals(1, session.getAllUnits().size());

        ReflectionTestUtils.invokeMethod(session, "processGuideBornSoldier", t0 + 1000);
        assertEquals(1, session.getAllUnits().size());

        ReflectionTestUtils.invokeMethod(session, "processGuideBornSoldier", t0 + 2001);
        assertEquals(2, session.getAllUnits().size());
    }

    @Test
    @DisplayName("nextstep/ecomptask 触发 closeborn 后应停止对应 step 出兵")
    void shouldStopSpawnWhenCloseStepTriggered() {
        BattleSession session = new BattleSession(7702L, "guide-born-stop");
        session.setMapId(1000);
        session.enableGuideBornSoldierByStep(1000, 15001);

        long t0 = System.currentTimeMillis();
        ReflectionTestUtils.invokeMethod(session, "processGuideBornSoldier", t0);
        assertEquals(1, session.getAllUnits().size());

        session.disableGuideBornSoldierByCloseStep(90013);
        ReflectionTestUtils.invokeMethod(session, "processGuideBornSoldier", t0 + 1001);
        assertEquals(1, session.getAllUnits().size());
    }
}
