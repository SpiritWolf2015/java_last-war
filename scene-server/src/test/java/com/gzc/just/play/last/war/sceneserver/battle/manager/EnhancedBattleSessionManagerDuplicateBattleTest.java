package com.gzc.just.play.last.war.sceneserver.battle.manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.UserNetInfoService;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.process.BattleSessionRegistry;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.process.UserNetRegistry;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleInfoQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleUserInfoQueryDao;

/**
 * 对齐 C++ CSSBattleMgr::OnMsgFromCS_CreateBattle（SSBattleMgr_CSMsg.cpp:37-41）：
 * battleId 已存在时 SHALL 拒绝重建，返回既有战斗且保持其会话与地图不变。
 */
@DisplayName("EnhancedBattleSessionManager：重复 CreateBattle 的拒绝语义")
class EnhancedBattleSessionManagerDuplicateBattleTest {

    @Test
    @DisplayName("同一 battleId 二次建战应返回既有战斗且不重建 runtime")
    void duplicateCreateBattleShouldKeepExistingRuntime() {
        BattleSessionRuntimeFactory runtimeFactory = mock(BattleSessionRuntimeFactory.class);
        BattleSession session = mock(BattleSession.class);
        BattleActorRuntime actorRuntime = mock(BattleActorRuntime.class);
        when(actorRuntime.getProcessingThread()).thenReturn(Thread.currentThread());
        when(session.actorRuntime()).thenReturn(actorRuntime);
        BattleInfo firstBattle = new BattleInfo();
        firstBattle.setBattleId(9601L);
        BattleInfoServices.SERVICE.setMapId(firstBattle, 1001);
        BattleRuntime runtime =
            new BattleRuntime(firstBattle, session);
        when(runtimeFactory.createRuntime(anyLong(), any(), any(), anyInt(), any(), any()))
            .thenReturn(runtime);

        EnhancedBattleSessionManager manager =
            new EnhancedBattleSessionManager(new BattleSessionRegistry(BattleInfoServices.SERVICE),
                runtimeFactory, new UserNetRegistry(),
                mock(GateServerManager.class), new ProcessBattleUserInfoQueryDao(), new ProcessBattleInfoQueryDao(),
                new UserNetInfoService(), BattleInfoServices.SERVICE, BattleUserInfoServices.SERVICE);

        BattleInfo created = manager.createBattleWithId(9601L, SceneBattleType.MATCH, 1001, 10);

        BattleInfo again = manager.createBattleWithId(9601L, SceneBattleType.GUIDE1, 1002, 10);

        assertSame(created, again, "重复建战 SHALL 返回既有战斗实例");
        assertSame(session, manager.getBattleSession(9601L), "重复建战 SHALL NOT 替换战斗会话");
        assertEquals(Integer.valueOf(1001), created.getMapId(), "重复建战 SHALL NOT 改写地图 ID");
        verify(runtimeFactory, times(1)).createRuntime(anyLong(), any(), any(), anyInt(), any(), any());
    }
}
