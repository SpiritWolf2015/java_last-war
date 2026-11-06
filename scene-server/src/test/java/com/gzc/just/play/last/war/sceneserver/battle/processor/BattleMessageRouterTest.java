package com.gzc.just.play.last.war.sceneserver.battle.processor;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleSeed;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;

@DisplayName("战斗内消息路由：battleType 差异化、回落与唯一归属")
class BattleMessageRouterTest {

    private static final int GUIDE_STEP = GCToSS.MsgNum.eMsgToGSToSSFromGC_AskGuideStepComp_VALUE;

    private static final int MOVE_DIR = GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMoveDir_VALUE;

    private static final int UNKNOWN = 999999;

    private BattleMessageRouter router(BattleInfo.BattleType type,
        Map<Integer, BattleMessageHandler> gcNormal,
        Map<Integer, BattleMessageHandler> gsNormal,
        Map<Integer, BattleMessageHandler> gcGuide,
        Map<Integer, BattleMessageHandler> gsGuide) {
        BattleSeed seed = new BattleSeed(101L, "Battle-101", 112L, type, null, null);
        return new BattleMessageRouter(seed, gcNormal, gsNormal, gcGuide, gsGuide);
    }

    @Test
    @DisplayName("GUIDE1 命中引导战覆盖 handler，不调用通用 handler")
    void guideBattleUsesGuideHandler() throws Exception {
        BattleMessageHandler normal = mock(BattleMessageHandler.class);
        BattleMessageHandler guide = mock(BattleMessageHandler.class);
        Map<Integer, BattleMessageHandler> gcNormal = new HashMap<>();
        gcNormal.put(GUIDE_STEP, normal);
        Map<Integer, BattleMessageHandler> gcGuide = new HashMap<>();
        gcGuide.put(GUIDE_STEP, guide);

        BattleMessageRouter router = router(BattleInfo.BattleType.GUIDE1, gcNormal,
            new HashMap<>(), gcGuide, new HashMap<>());
        router.route(1L, GUIDE_STEP, new byte[0], null);

        verify(guide).handle(eq(1L), eq(GUIDE_STEP), any(), any());
        verifyNoInteractions(normal);
    }

    @Test
    @DisplayName("GUIDE2 同样走引导战表")
    void guide2BattleUsesGuideHandler() throws Exception {
        BattleMessageHandler guide = mock(BattleMessageHandler.class);
        Map<Integer, BattleMessageHandler> gcGuide = new HashMap<>();
        gcGuide.put(GUIDE_STEP, guide);

        BattleMessageRouter router = router(BattleInfo.BattleType.GUIDE2, new HashMap<>(),
            new HashMap<>(), gcGuide, new HashMap<>());
        router.route(1L, GUIDE_STEP, new byte[0], null);

        verify(guide).handle(eq(1L), eq(GUIDE_STEP), any(), any());
    }

    @Test
    @DisplayName("通用战斗命中通用 handler，引导战 handler 不参与")
    void normalBattleUsesNormalHandler() throws Exception {
        BattleMessageHandler normal = mock(BattleMessageHandler.class);
        BattleMessageHandler guide = mock(BattleMessageHandler.class);
        Map<Integer, BattleMessageHandler> gcNormal = new HashMap<>();
        gcNormal.put(GUIDE_STEP, normal);
        Map<Integer, BattleMessageHandler> gcGuide = new HashMap<>();
        gcGuide.put(GUIDE_STEP, guide);

        BattleMessageRouter router = router(BattleInfo.BattleType.MATCH, gcNormal,
            new HashMap<>(), gcGuide, new HashMap<>());
        router.route(1L, GUIDE_STEP, new byte[0], null);

        verify(normal).handle(eq(1L), eq(GUIDE_STEP), any(), any());
        verifyNoInteractions(guide);
    }

    @Test
    @DisplayName("引导战未覆盖的 msgId 回落通用表")
    void guideBattleFallsBackToNormal() throws Exception {
        BattleMessageHandler normal = mock(BattleMessageHandler.class);
        Map<Integer, BattleMessageHandler> gcNormal = new HashMap<>();
        gcNormal.put(MOVE_DIR, normal);

        BattleMessageRouter router = router(BattleInfo.BattleType.GUIDE1, gcNormal,
            new HashMap<>(), new HashMap<>(), new HashMap<>());
        router.route(1L, MOVE_DIR, new byte[0], null);

        verify(normal).handle(eq(1L), eq(MOVE_DIR), any(), any());
    }

    @Test
    @DisplayName("未注册 msgId 显式失败，信息含 battleId / 来源命名空间 / msgId")
    void unregisteredMsgIdFails() {
        BattleMessageRouter router = router(BattleInfo.BattleType.MATCH, new HashMap<>(),
            new HashMap<>(), new HashMap<>(), new HashMap<>());

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> router.route(1L, UNKNOWN, new byte[0], null));
        String detail = ex.getMessage();
        assertTrue(detail.contains("battleId=101"), detail);
        assertTrue(detail.contains("msgId=" + UNKNOWN), detail);
        assertTrue(detail.contains("namespaces="), detail);
    }

    @Test
    @DisplayName("GC 与 GS 表同 msgId 命中时归属歧义显式失败")
    void ambiguousPeerFails() {
        Map<Integer, BattleMessageHandler> gc = new HashMap<>();
        gc.put(MOVE_DIR, mock(BattleMessageHandler.class));
        Map<Integer, BattleMessageHandler> gs = new HashMap<>();
        gs.put(MOVE_DIR, mock(BattleMessageHandler.class));
        BattleMessageRouter router = router(BattleInfo.BattleType.MATCH, gc, gs,
            new HashMap<>(), new HashMap<>());

        assertThrows(IllegalStateException.class,
            () -> router.route(1L, MOVE_DIR, new byte[0], null));
    }

    @Test
    @DisplayName("不同来源命名空间各自登记同数值 msgId 时，各自分发互不覆盖")
    void sameMsgIdInDifferentNamespacesDoNotOverwrite() throws Exception {
        BattleMessageHandler gcHandler = mock(BattleMessageHandler.class);
        Map<Integer, BattleMessageHandler> gc = new HashMap<>();
        gc.put(MOVE_DIR, gcHandler);
        BattleMessageRouter gcRouter = router(BattleInfo.BattleType.MATCH, gc, new HashMap<>(),
            new HashMap<>(), new HashMap<>());
        gcRouter.route(1L, MOVE_DIR, new byte[0], null);
        verify(gcHandler).handle(eq(1L), eq(MOVE_DIR), any(), any());

        BattleMessageHandler gsHandler = mock(BattleMessageHandler.class);
        Map<Integer, BattleMessageHandler> gs = new HashMap<>();
        gs.put(MOVE_DIR, gsHandler);
        BattleMessageRouter gsRouter = router(BattleInfo.BattleType.MATCH, new HashMap<>(), gs,
            new HashMap<>(), new HashMap<>());
        gsRouter.route(1L, MOVE_DIR, new byte[0], null);
        verify(gsHandler).handle(eq(1L), eq(MOVE_DIR), any(), any());
    }

    @Test
    @DisplayName("两场战斗的路由状态互相隔离，一条消息不会投递到另一场战斗")
    void twoBattlesHaveIsolatedRouters() throws Exception {
        BattleMessageHandler firstHandler = mock(BattleMessageHandler.class);
        BattleMessageHandler secondHandler = mock(BattleMessageHandler.class);
        Map<Integer, BattleMessageHandler> firstMap = new HashMap<>();
        firstMap.put(MOVE_DIR, firstHandler);
        Map<Integer, BattleMessageHandler> secondMap = new HashMap<>();
        secondMap.put(MOVE_DIR, secondHandler);

        BattleMessageRouter first = new BattleMessageRouter(
            new BattleSeed(101L, "Battle-A", 112L, BattleInfo.BattleType.MATCH, null, null),
            firstMap, new HashMap<>(), new HashMap<>(), new HashMap<>());
        BattleMessageRouter second = new BattleMessageRouter(
            new BattleSeed(202L, "Battle-B", 112L, BattleInfo.BattleType.MATCH, null, null),
            secondMap, new HashMap<>(), new HashMap<>(), new HashMap<>());

        first.route(1L, MOVE_DIR, new byte[0], null);
        verify(firstHandler).handle(eq(1L), eq(MOVE_DIR), any(), any());
        verifyNoInteractions(secondHandler);

        second.route(2L, MOVE_DIR, new byte[0], null);
        verify(secondHandler).handle(eq(2L), eq(MOVE_DIR), any(), any());
        verify(firstHandler, times(1)).handle(anyLong(), anyInt(), any(), any());
    }
}
