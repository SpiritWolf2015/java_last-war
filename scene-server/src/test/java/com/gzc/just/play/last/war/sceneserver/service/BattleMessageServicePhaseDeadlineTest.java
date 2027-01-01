package com.gzc.just.play.last.war.sceneserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoServices;
import com.gzc.just.play.last.war.sceneserver.config.BattlePhaseDurationConfig;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.process.ImmediateCommandAnswer;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleInfoQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleUserInfoQueryDao;

/**
 * `BattleMessageService` 创建战斗时预写的阶段 deadline 须与 `BattleService` 读同一份配置：
 * 选英雄 deadline = now + 选英雄时长，选符文 deadline = now + 选英雄时长 + 选符文时长。
 */
@DisplayName("BattleMessageService：创建战斗时的阶段 deadline")
class BattleMessageServicePhaseDeadlineTest {

    private static void setField(Object target, String fieldName, Object value) {
        try {
            Field f = target.getClass().getDeclaredField(fieldName);
            f.setAccessible(true);
            f.set(target, value);
        } catch (Exception e) {
            throw new RuntimeException("Failed to set field: " + fieldName, e);
        }
    }

    @Test
    @DisplayName("选英雄 / 选符文 deadline 按配置叠加（2 秒 + 3 秒）")
    void deadlinesUseConfiguredDurations() {
        BattleMessageService svc = new BattleMessageService();

        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        when(mgr.submitGlobalCommand(any())).thenAnswer(new ImmediateCommandAnswer());
        BattleInfo battle = new BattleInfo();
        when(mgr.createBattleWithId(anyLong(), any(), anyInt(), anyInt())).thenReturn(battle);

        setField(svc, "enhancedBattleSessionManager", mgr);
        setField(svc, "gateServerManager", mock(GateServerManager.class));
        setField(svc, "battlePhaseDurations", new BattlePhaseDurationConfig(2, 3, 4));
        setField(svc, "battleTypeService", new BattleTypeService());
        setField(svc, "battleInfoAccess", BattleInfoServices.SERVICE);
        setField(svc, "battleUserInfoAccess", BattleUserInfoServices.SERVICE);
        setField(svc, "processBattleUserInfoQueryDao", new ProcessBattleUserInfoQueryDao());
        setField(svc, "processBattleInfoQueryDao", new ProcessBattleInfoQueryDao());

        CSToSS.CreateBattle request = CSToSS.CreateBattle.newBuilder()
            .setBattleid(777L)
            .setMapid(1001)
            .build();

        assertTrue(svc.handleCreateBattle(null, null, 0, request.toByteArray()), "建战应成功");

        assertEquals(BattleState.SELECTING_HERO, BattleInfoServices.SERVICE.getStatus(battle));
        assertEquals(2_000L, battle.getSelectHeroDeadline() - battle.getStartTime(),
            "选英雄 deadline = now + 选英雄时长");
        assertEquals(5_000L, battle.getSelectRuneDeadline() - battle.getStartTime(),
            "选符文 deadline = now + 选英雄时长 + 选符文时长");
    }
}
