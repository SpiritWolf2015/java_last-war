package com.gzc.just.play.last.war.sceneserver.battle.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.config.BattlePhaseDurationConfig;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.process.BattleService;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.process.ImmediateCommandAnswer;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleInfoQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleUserInfoQueryDao;
import com.gzc.just.play.last.war.sceneserver.service.BattleMessageService;

/**
 * Requirement：选英雄阶段 SHALL 让 AI 参与并广播选择结果（spec B1）。
 *
 * <p>对齐 C++ CSSBattle::CheckSelectHeroTimeout（SSBattle.cpp:206-285）：
 * AI 首轮只生成随机时间点，到点先广播 TryToChooseHero，达到次数/超时后广播 HeroInfo，
 * 英雄从机器人池去重取；建战时 SHALL NOT 把 AI 直接标为已选。
 */
@DisplayName("AI 选英雄阶段门禁")
class AiHeroSelectPhaseTest {

    private static final int POOL_SIZE = 5;

    private static final long AI_GUID_BASE = 900_000_000L;

    /** 池替身：只改英雄池口径，其余沿用真实 UnitConfigManager。 */
    private static final class StubUnitConfigManager extends UnitConfigManager {

        private final List<Integer> pool = new ArrayList<>();

        private StubUnitConfigManager() {
            for (int i = 0; i < POOL_SIZE; i++) {
                pool.add(10001 + i);
            }
        }

        @Override
        public List<Integer> getRobotChooseHeroList() {
            return pool;
        }
    }

    private static BattleInfo battle(long deadline) {
        BattleInfo battle = new BattleInfo();
        battle.setBattleId(9701L);
        BattleInfoServices.SERVICE.setStatus(battle, BattleState.SELECTING_HERO);
        battle.setSelectHeroDeadline(deadline);
        addUser(battle, 1L, 1, false, true);
        for (int seat = 2; seat <= 6; seat++) {
            addUser(battle, AI_GUID_BASE + seat, seat, true, true);
        }
        return battle;
    }

    private static void addUser(BattleInfo battle, long guid, int seat, boolean ai, boolean loadComplete) {
        BattleUserInfo user = new BattleUserInfo();
        user.setUserId(guid);
        BattleUserInfoServices.SERVICE.setPosition(user, seat);
        BattleUserInfoServices.SERVICE.setIsAI(user, ai);
        user.setLoadComplete(loadComplete);
        user.setHeroChoosed(!ai);
        battle.getPlayerInfos().put(guid, user);
    }

    private static BattleService service(BattleInfo battle) {
        BattleService service = mock(BattleService.class);
        // 对齐真实 BattleService：试选/最终选定都会回写 characterTypeId，供 RandomPickHero 去重
        doAnswer(inv -> {
            BattleUserInfo user = battle.getPlayerInfos().get(inv.getArgument(0));
            if (user != null) {
                user.setCharacterTypeId(inv.getArgument(1));
            }
            return true;
        }).when(service).trySelectHero(anyLong(), anyInt(), any());
        doAnswer(inv -> {
            BattleUserInfo user = battle.getPlayerInfos().get(inv.getArgument(0));
            if (user != null) {
                user.setCharacterTypeId(inv.getArgument(1));
                user.setHeroChoosed(true);
            }
            return true;
        }).when(service).selectHero(anyLong(), anyInt());
        return service;
    }

    /** B1 AI 先试选、再最终选定，且英雄从池中互不重复。 */
    @Test
    @DisplayName("B1 AI 随机延时试选并最终选定，英雄去重")
    void scenarioB1_aiTrySelectThenFinalSelect() {
        BattleInfo battle = battle(Long.MAX_VALUE);
        BattleService service = service(battle);
        AiHeroSelectTickSystem system = new AiHeroSelectTickSystem(service, new StubUnitConfigManager(),
            BattleInfoServices.SERVICE, BattleUserInfoServices.SERVICE);

        long now = 1_000_000L;
        system.tick(battle, now, null);
        verify(service, never()).trySelectHero(anyLong(), anyInt(), any());
        verify(service, never()).selectHero(anyLong(), anyInt());
        assertEquals(5, battle.getAiHeroSelectStates().size(), "首轮 SHALL 为 5 个 AI 生成计时状态");

        for (int round = 1; round <= 12; round++) {
            system.tick(battle, now + round * 3000L, null);
        }

        verify(service, atLeast(1)).trySelectHero(anyLong(), anyInt(), any());
        ArgumentCaptor<Integer> heroIds = ArgumentCaptor.forClass(Integer.class);
        verify(service, org.mockito.Mockito.times(5)).selectHero(anyLong(), heroIds.capture());
        Set<Integer> distinct = new HashSet<>(heroIds.getAllValues());
        assertEquals(5, distinct.size(), "5 个 AI 的最终英雄 SHALL 两两不同，实际=" + heroIds.getAllValues());
        for (int id : distinct) {
            assertTrue(id >= 10001 && id <= 10005, "英雄 SHALL 取自机器人池，实际=" + id);
        }
        for (BattleUserInfo user : battle.getPlayerInfos().values()) {
            if (Boolean.TRUE.equals(BattleUserInfoServices.SERVICE.getIsAI(user))) {
                assertTrue(Boolean.TRUE.equals(BattleUserInfoServices.SERVICE.getHeroChoosed(user)),
                    "AI SHALL 最终锁定英雄");
            }
        }
    }

    /** B1 阶段超时 SHALL 强制指派所有未选 AI，不再试选。 */
    @Test
    @DisplayName("B1 选英雄超时强制最终选定")
    void scenarioB1_timeoutForcesFinalSelect() {
        long now = 1_000_000L;
        BattleInfo battle = battle(now - 1);
        BattleService service = service(battle);
        AiHeroSelectTickSystem system = new AiHeroSelectTickSystem(service, new StubUnitConfigManager(),
            BattleInfoServices.SERVICE, BattleUserInfoServices.SERVICE);

        system.tick(battle, now, null);
        system.tick(battle, now + 1, null);
        verify(service, never()).trySelectHero(anyLong(), anyInt(), any());
        verify(service, org.mockito.Mockito.times(5)).selectHero(anyLong(), anyInt());
    }

    /** B1 建战时 SHALL NOT 把 AI 直接标为已选（真红：恢复即 FAIL）。 */
    @Test
    @DisplayName("B1 CreateBattle 不把 AI 直接标记为已选英雄")
    void scenarioB1_createBattleKeepsAiUnchosen() {
        EnhancedBattleSessionManager manager = mock(EnhancedBattleSessionManager.class);
        when(manager.submitGlobalCommand(any())).thenAnswer(new ImmediateCommandAnswer());
        when(manager.getBattleInfo(anyLong())).thenReturn(null);
        when(manager.createBattleWithId(anyLong(), any(), anyInt(), anyInt())).thenReturn(new BattleInfo());
        when(manager.getBattleSession(anyLong())).thenReturn(null);
        when(manager.addPlayerToBattle(anyLong(), any())).thenReturn(true);
        BattleMessageService messageService =
            new BattleMessageService(manager, mock(GateServerManager.class), new BattlePhaseDurationConfig(), null,
                new ProcessBattleUserInfoQueryDao(), new ProcessBattleInfoQueryDao(), new BattleTypeService(),
                    BattleInfoServices.SERVICE, BattleUserInfoServices.SERVICE, BattleValueFactoryServices.DAO);

        CSToSS.CreateBattle.CreateBattleUserInfo ai = CSToSS.CreateBattle.CreateBattleUserInfo.newBuilder()
            .setGuid(AI_GUID_BASE + 2)
            .setSeat(2)
            .setIfAiRobot(true)
            .build();
        CSToSS.CreateBattle request = CSToSS.CreateBattle.newBuilder()
            .setBattleid(9702L)
            .setMapid(1001)
            .addUserinfo(ai)
            .build();

        assertTrue(messageService.handleCreateBattle(null, null, 0, request.toByteArray()));

        ArgumentCaptor<BattleUserInfo> captor = ArgumentCaptor.forClass(BattleUserInfo.class);
        verify(manager).addPlayerToBattle(anyLong(), captor.capture());
        BattleUserInfo added = captor.getValue();
        assertTrue(Boolean.TRUE.equals(BattleUserInfoServices.SERVICE.getIsAI(added)));
        assertFalse(Boolean.TRUE.equals(BattleUserInfoServices.SERVICE.getHeroChoosed(added)),
            "AI SHALL 由选英雄阶段驱动选定，建战时不直接标记已选");
        assertTrue(added.isLoadComplete(), "AI 无客户端加载过程，SHALL 直接视为已加载");
    }
}
