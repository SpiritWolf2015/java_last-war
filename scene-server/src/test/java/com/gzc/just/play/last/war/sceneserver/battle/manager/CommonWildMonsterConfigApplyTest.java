package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.gzc.just.play.last.war.sceneserver.config.CommonWildMonsterConfigManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("通用野怪配置接入 battle 初始化")
class CommonWildMonsterConfigApplyTest {

    @Test
    @DisplayName("Map 延迟参数应对 level1 刷新生效")
    void applyToSessionShouldInitDelayAndSpawnPoint() {
        BattleSession session = new BattleSession(7801L, "common-wild-config-apply");
        session.setMapId(1001);

        CommonWildMonsterConfigManager.getInstance().applyToSession(1001, session);

        long t0 = System.currentTimeMillis();
        ReflectionTestUtils.invokeMethod(session, "processCommonWildMonsterBorn", t0);
        assertEquals(0, session.getGuideWildMonsterAliveCount(1));

        long due = t0 + 20_000L;
        for (int i = 0; i < 5 && session.getGuideWildMonsterAliveCount(1) == 0; i++) {
            ReflectionTestUtils.invokeMethod(session, "processCommonWildMonsterBorn", due + i * 1000L);
        }
        assertTrue(session.getGuideWildMonsterAliveCount(1) > 0);
    }
}
