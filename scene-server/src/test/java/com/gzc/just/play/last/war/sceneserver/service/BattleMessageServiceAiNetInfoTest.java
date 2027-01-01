package com.gzc.just.play.last.war.sceneserver.service;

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

@DisplayName("BattleMessageService：AI 玩家不登记 netinfo")
class BattleMessageServiceAiNetInfoTest {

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
    @DisplayName("AI 的 usernetinfo 值为 0 时不应调用 updateUserNetInfo")
    void aiUserWithZeroNetInfoShouldNotRegisterNetInfo() {
        BattleMessageService svc = new BattleMessageService();
        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        when(mgr.submitGlobalCommand(any())).thenAnswer(new ImmediateCommandAnswer());
        BattleInfo battle = new BattleInfo();
        battle.setBattleId(779L);
        when(mgr.getBattleInfo(779L)).thenReturn(null);
        when(mgr.createBattleWithId(anyLong(), any(), anyInt(), anyInt())).thenReturn(battle);

        setField(svc, "enhancedBattleSessionManager", mgr);
        setField(svc, "gateServerManager", mock(GateServerManager.class));
        setField(svc, "battlePhaseDurations", new BattlePhaseDurationConfig(2, 3, 4));
        setField(svc, "battleTypeService", new BattleTypeService());
        setField(svc, "battleInfoAccess", BattleInfoServices.SERVICE);
        setField(svc, "battleUserInfoAccess", BattleUserInfoServices.SERVICE);

        CSToSS.CreateBattle.CreateBattleUserInfo ai = CSToSS.CreateBattle.CreateBattleUserInfo.newBuilder()
            .setGuid(900000003L)
            .setNickName("血腥弑神者")
            .setSeat(3)
            .setIfAiRobot(true)
            .setUsernetinfo(CSToSS.SUserNetInfo.newBuilder().setN32GSID(1).setN32GCNSID(0).build())
            .build();
        CSToSS.CreateBattle request = CSToSS.CreateBattle.newBuilder()
            .setBattleid(779L)
            .setMapid(1001)
            .addUserinfo(ai)
            .build();

        svc.handleCreateBattle(null, null, 0, request.toByteArray());

        verify(mgr, never()).updateUserNetInfo(anyLong(), anyInt(), anyInt());
    }
}
