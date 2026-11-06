package com.gzc.just.play.last.war.sceneserver.battle.processor.handler;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.battle.handler.VirtualThreadBattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.handler.VirtualThreadBattleMessageHandler.EnterBattleResult;
import com.gzc.just.play.last.war.sceneserver.battle.move.MoveDirResult;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageOutbound;

/**
 * 22 个战斗内消息的 handler 分发语义回归：逐个验证 protobuf 解析后委托到正确的 service 方法。
 *
 * <p>替代 5.2 删除的旧 switch 路径用例。参数值正确性由既有 {@code VirtualThreadBattleMessageHandler*Test}
 * 覆盖，本测试只锁定「msgId → handler → service 方法」这一层映射；载荷统一用最小合法值，
 * 其中 {@code MoveDir} / {@code MoveTar} 须带嵌套字段才能触发委托。
 */
@DisplayName("战斗内消息 handler：22 个 msgId 分发语义回归")
class BattleMessageHandlerDispatchTest {

    private static final byte[] EMPTY = new byte[0];

    /** 单个分发用例：处理器工厂、入站载荷、委托断言。 */
    private record DispatchCase(String name,
        BiFunction<VirtualThreadBattleMessageHandler, BattleMessageOutbound, BattleMessageHandler> factory,
        byte[] payload,
        BiConsumer<VirtualThreadBattleMessageHandler, BattleMessageOutbound> verify) {
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dispatchCases")
    @DisplayName("每个 msgId 委托到唯一对应的 service 方法")
    void dispatchesToService(DispatchCase testCase) throws Exception {
        VirtualThreadBattleMessageHandler service = mock(VirtualThreadBattleMessageHandler.class);
        BattleMessageOutbound outbound = mock(BattleMessageOutbound.class);
        when(service.handleAskEnterBattle(any(), any(), any(), any(), any()))
            .thenReturn(mock(EnterBattleResult.class));
        when(service.handlePlayerMove(any(), any(), any()))
            .thenReturn(mock(MoveDirResult.class));

        BattleMessageHandler handler = testCase.factory().apply(service, outbound);
        handler.handle(1L, 0, testCase.payload(), null);
        testCase.verify().accept(service, outbound);
    }

    private static Stream<DispatchCase> dispatchCases() {
        byte[] moveDir = GCToSS.MoveDir.newBuilder()
            .setDir(GCToSS.Dir.newBuilder().setX(1F).setZ(2F)).build().toByteArray();
        byte[] moveTar = GCToSS.MoveTar.newBuilder()
            .setPos(GCToSS.Pos.newBuilder().setX(1F).setZ(2F)).build().toByteArray();
        return Stream.of(
            c("AskEnterBattle", (s, o) -> new AskEnterBattleMessageHandler(s, o), EMPTY,
                (s, o) -> verify(s).handleAskEnterBattle(any(), any(), any(), any(), any())),
            c("AskMoveDir", (s, o) -> new AskMoveDirMessageHandler(s), moveDir,
                (s, o) -> verify(s).handlePlayerMove(any(), any(), any())),
            c("AskStopMove", (s, o) -> new AskStopMoveMessageHandler(s), EMPTY,
                (s, o) -> verify(s).handleStopMove(any())),
            c("AskBuyGoods", (s, o) -> new AskBuyGoodsMessageHandler(s), EMPTY,
                (s, o) -> verify(s).handleBuyGoods(any(), any())),
            c("AskUseGoods", (s, o) -> new AskUseGoodsMessageHandler(s), EMPTY,
                (s, o) -> verify(s).handleUseGoods(any(), any())),
            c("AskSellGoods", (s, o) -> new AskSellGoodsMessageHandler(s), EMPTY,
                (s, o) -> verify(s).handleSellGoods(any(), any())),
            c("AskMoveGoods", (s, o) -> new AskMoveGoodsMessageHandler(s), EMPTY,
                (s, o) -> verify(s).handleMoveGoods(any(), any(), any())),
            c("AskBuyRebornHero", (s, o) -> new AskBuyRebornHeroMessageHandler(s), EMPTY,
                (s, o) -> verify(s).handleBuyRebornHero(any())),
            c("AskTrySelectHero", (s, o) -> new AskTrySelectHeroMessageHandler(s), EMPTY,
                (s, o) -> verify(s).handleTrySelectHero(any(), any())),
            c("AskSelectHero", (s, o) -> new AskSelectHeroMessageHandler(s), EMPTY,
                (s, o) -> verify(s).handleSelectHero(any(), any())),
            c("AskSelectRunePage", (s, o) -> new AskSelectRunePageMessageHandler(s), EMPTY,
                (s, o) -> verify(s).handleSelectRunePage(any(), any())),
            c("ReportLoadBattleComplete", (s, o) -> new ReportLoadBattleCompleteMessageHandler(s), EMPTY,
                (s, o) -> verify(s).handleLoadBattleComplete(any())),
            c("AskAbsorbMonster", (s, o) -> new AskAbsorbMonsterMessageHandler(s), EMPTY,
                (s, o) -> verify(s).handleAbsorbMonster(any(), any())),
            c("AskMovePos", (s, o) -> new AskMovePosMessageHandler(s), moveTar,
                (s, o) -> verify(s).handleMoveToPosition(any(), anyDouble(), anyDouble())),
            c("AskLockTarget", (s, o) -> new AskLockTargetMessageHandler(s), EMPTY,
                (s, o) -> verify(s).handleLockTarget(any(), any())),
            c("AskUseSkill", (s, o) -> new AskUseSkillMessageHandler(s), EMPTY,
                (s, o) -> verify(s).handlePlayerAttack(any(), any(), any())),
            c("AskQuickBattleEnd", (s, o) -> new AskQuickBattleEndMessageHandler(s), EMPTY,
                (s, o) -> verify(s).handleQuickBattleEnd(any())),
            c("AskGuideStepComp", (s, o) -> new AskGuideStepCompMessageHandler(s), EMPTY,
                (s, o) -> verify(s).handleGuideStepComp(any(), any())),
            c("AskGasExplosion", (s, o) -> new AskGasExplosionMessageHandler(s), EMPTY,
                (s, o) -> verify(s).handleGasExplosion(any())),
            c("ReportAltarStrawSolder", (s, o) -> new ReportAltarStrawSolderMessageHandler(s), EMPTY,
                (s, o) -> verify(s).handleReportAltarStrawSolder(any(), any())),
            c("AskAttack", (s, o) -> new AskAttackMessageHandler(s), EMPTY,
                (s, o) -> verify(s).handlePlayerAttack(any(), any(), any())),
            c("AskAutoAttack", (s, o) -> new AskAutoAttackMessageHandler(s), EMPTY,
                (s, o) -> verify(s).handlePlayerAttack(any(), any(), any())));
    }

    private static DispatchCase c(String name,
        BiFunction<VirtualThreadBattleMessageHandler, BattleMessageOutbound, BattleMessageHandler> factory,
        byte[] payload,
        BiConsumer<VirtualThreadBattleMessageHandler, BattleMessageOutbound> verify) {
        return new DispatchCase(name, factory, payload, verify);
    }
}
