package com.gzc.just.play.last.war.sceneserver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleTypeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoServices;
import com.gzc.just.play.last.war.sceneserver.config.BattlePhaseDurationConfig;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.process.ImmediateCommandAnswer;

/**
 * 对齐 C++ CSSBattleMgr::OnMsgFromCS_CreateBattle（SSBattleMgr_CSMsg.cpp:37-41）早退语义：
 * battleId 已存在时不重装配、不加玩家、不改写阶段 deadline。
 */
@DisplayName("BattleMessageService：重复 CreateBattle 早退")
class BattleMessageServiceDuplicateCreateBattleTest {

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
    @DisplayName("battleId 已存在时应早退：不建战、不加玩家、不改 deadline")
    void duplicateCreateBattleShouldBeIgnored() {
        BattleMessageService svc = new BattleMessageService();
        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        when(mgr.submitGlobalCommand(any())).thenAnswer(new ImmediateCommandAnswer());

        BattleInfo existing = new BattleInfo();
        existing.setBattleId(778L);
        existing.setSelectHeroDeadline(11_000L);
        existing.setSelectRuneDeadline(22_000L);
        when(mgr.getBattleInfo(778L)).thenReturn(existing);

        setField(svc, "enhancedBattleSessionManager", mgr);
        setField(svc, "gateServerManager", mock(GateServerManager.class));
        setField(svc, "battlePhaseDurations", new BattlePhaseDurationConfig(2, 3, 4));
        setField(svc, "battleTypeService", new BattleTypeService());
        setField(svc, "battleInfoAccess", BattleInfoServices.SERVICE);
        setField(svc, "battleUserInfoAccess", BattleUserInfoServices.SERVICE);

        CSToSS.CreateBattle request = CSToSS.CreateBattle.newBuilder()
            .setBattleid(778L)
            .setMapid(1001)
            .build();

        assertTrue(svc.handleCreateBattle(null, null, 0, request.toByteArray()), "重复建战应作为已处理返回");

        verify(mgr, never()).createBattleWithId(anyLong(), any(), anyInt(), anyInt());
        verify(mgr, never()).addPlayerToBattle(any(), any());
        assertEquals(11_000L, existing.getSelectHeroDeadline(), "重复建战 SHALL NOT 改写选英雄 deadline");
        assertEquals(22_000L, existing.getSelectRuneDeadline(), "重复建战 SHALL NOT 改写选符文 deadline");
    }
}
