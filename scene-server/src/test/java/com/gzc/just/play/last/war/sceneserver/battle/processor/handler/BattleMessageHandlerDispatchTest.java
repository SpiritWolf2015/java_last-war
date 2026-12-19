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
import com.gzc.just.play.last.war.sceneserver.battle.action.BattleSpecialActionMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleCombatMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleEntryMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.model.EnterBattleResult;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleMovementMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.move.MoveDirResult;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.recovery.BattleRecoveryMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattlePlayerStateMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.system.EnterBattleResultService;
import com.gzc.just.play.last.war.sceneserver.battle.system.MoveDirResultService;

/**
 * 22 个战斗内消息的 handler 分发语义回归：逐个验证 protobuf 解析后委托到正确的 service 方法。
 *
 * <p>替代 5.2 删除的旧 switch 路径用例。参数值正确性由各能力域 service 的定向测试
 * 覆盖，本测试只锁定「msgId → handler → service 方法」这一层映射；载荷统一用最小合法值，
 * 其中 {@code MoveDir} / {@code MoveTar} 须带嵌套字段才能触发委托。
 */
@DisplayName("战斗内消息 handler：22 个 msgId 分发语义回归")
class BattleMessageHandlerDispatchTest {

    private static final byte[] EMPTY = new byte[0];

    /** 分发用例的服务 mock 载体：facade 与已拆分的能力域 service 各自独立，后续批次按需扩组件。 */
    private record ServiceMocks(BattleGoodsMessageService goods,
        BattleCombatMessageService combat,
        BattleSpecialActionMessageService specialAction, BattleRecoveryMessageService recovery,
        BattleMovementMessageService movement, BattleEntryMessageService entry,
        BattlePlayerStateMessageService playerState) {
    }

    /** 单个分发用例：处理器工厂、入站载荷、委托断言。 */
    private record DispatchCase(String name,
        BiFunction<ServiceMocks, BattleMessageOutbound, BattleMessageHandler> factory,
        byte[] payload,
        BiConsumer<ServiceMocks, BattleMessageOutbound> verify) {
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("dispatchCases")
    @DisplayName("每个 msgId 委托到唯一对应的 service 方法")
    void dispatchesToService(DispatchCase testCase) throws Exception {
        ServiceMocks mocks = new ServiceMocks(mock(BattleGoodsMessageService.class),
            mock(BattleCombatMessageService.class),
            mock(BattleSpecialActionMessageService.class), mock(BattleRecoveryMessageService.class),
            mock(BattleMovementMessageService.class), mock(BattleEntryMessageService.class),
            mock(BattlePlayerStateMessageService.class));
        BattleMessageOutbound outbound = mock(BattleMessageOutbound.class);
        when(mocks.entry().handleAskEnterBattle(any(), any(), any(), any(), any()))
            .thenReturn(mock(EnterBattleResult.class));
        when(mocks.movement().handlePlayerMove(any(), any(), any()))
            .thenReturn(mock(MoveDirResult.class));

        BattleMessageHandler handler = testCase.factory().apply(mocks, outbound);
        handler.handle(1L, 0, testCase.payload(), null);
        testCase.verify().accept(mocks, outbound);
    }

    private static Stream<DispatchCase> dispatchCases() {
        byte[] moveDir = GCToSS.MoveDir.newBuilder()
            .setDir(GCToSS.Dir.newBuilder().setX(1F).setZ(2F)).build().toByteArray();
        byte[] moveTar = GCToSS.MoveTar.newBuilder()
            .setPos(GCToSS.Pos.newBuilder().setX(1F).setZ(2F)).build().toByteArray();
        return Stream.of(
                        c("AskEnterBattle", (m, o) -> new AskEnterBattleMessageHandler(m.entry(), o,
                new EnterBattleResultService()),
                EMPTY,
                (m, o) -> verify(m.entry()).handleAskEnterBattle(any(), any(), any(), any(), any())),
            c("AskMoveDir", (m, o) -> new AskMoveDirMessageHandler(m.movement(), new MoveDirResultService()), moveDir,
                (m, o) -> verify(m.movement()).handlePlayerMove(any(), any(), any())),
            c("AskStopMove", (m, o) -> new AskStopMoveMessageHandler(m.movement()), EMPTY,
                (m, o) -> verify(m.movement()).handleStopMove(any())),
            c("AskBuyGoods", (m, o) -> new AskBuyGoodsMessageHandler(m.goods()), EMPTY,
                (m, o) -> verify(m.goods()).handleBuyGoods(any(), any())),
            c("AskUseGoods", (m, o) -> new AskUseGoodsMessageHandler(m.goods()), EMPTY,
                (m, o) -> verify(m.goods()).handleUseGoods(any(), any())),
            c("AskSellGoods", (m, o) -> new AskSellGoodsMessageHandler(m.goods()), EMPTY,
                (m, o) -> verify(m.goods()).handleSellGoods(any(), any())),
            c("AskMoveGoods", (m, o) -> new AskMoveGoodsMessageHandler(m.goods()), EMPTY,
                (m, o) -> verify(m.goods()).handleMoveGoods(any(), any(), any())),
            c("AskBuyRebornHero", (m, o) -> new AskBuyRebornHeroMessageHandler(m.recovery()), EMPTY,
                (m, o) -> verify(m.recovery()).handleBuyRebornHero(any())),
            c("AskTrySelectHero", (m, o) -> new AskTrySelectHeroMessageHandler(m.playerState()), EMPTY,
                (m, o) -> verify(m.playerState()).handleTrySelectHero(any(), any())),
            c("AskSelectHero", (m, o) -> new AskSelectHeroMessageHandler(m.playerState()), EMPTY,
                (m, o) -> verify(m.playerState()).handleSelectHero(any(), any())),
            c("AskSelectRunePage", (m, o) -> new AskSelectRunePageMessageHandler(m.playerState()), EMPTY,
                (m, o) -> verify(m.playerState()).handleSelectRunePage(any(), any())),
            c("ReportLoadBattleComplete", (m, o) -> new ReportLoadBattleCompleteMessageHandler(m.playerState()), EMPTY,
                (m, o) -> verify(m.playerState()).handleLoadBattleComplete(any())),
            c("AskAbsorbMonster", (m, o) -> new AskAbsorbMonsterMessageHandler(m.specialAction()), EMPTY,
                (m, o) -> verify(m.specialAction()).handleAbsorbMonster(any(), any())),
            c("AskMovePos", (m, o) -> new AskMovePosMessageHandler(m.movement()), moveTar,
                (m, o) -> verify(m.movement()).handleMoveToPosition(any(), anyDouble(), anyDouble())),
            c("AskLockTarget", (m, o) -> new AskLockTargetMessageHandler(m.combat()), EMPTY,
                (m, o) -> verify(m.combat()).handleLockTarget(any(), any())),
            c("AskUseSkill", (m, o) -> new AskUseSkillMessageHandler(m.combat()), EMPTY,
                (m, o) -> verify(m.combat()).handlePlayerAttack(any(), any(), any())),
            c("AskQuickBattleEnd", (m, o) -> new AskQuickBattleEndMessageHandler(m.playerState()), EMPTY,
                (m, o) -> verify(m.playerState()).handleQuickBattleEnd(any())),
            c("AskGuideStepComp", (m, o) -> new AskGuideStepCompMessageHandler(m.playerState()), EMPTY,
                (m, o) -> verify(m.playerState()).handleGuideStepComp(any(), any())),
            c("AskGasExplosion", (m, o) -> new AskGasExplosionMessageHandler(m.specialAction()), EMPTY,
                (m, o) -> verify(m.specialAction()).handleGasExplosion(any())),
            c("ReportAltarStrawSolder", (m, o) -> new ReportAltarStrawSolderMessageHandler(m.playerState()), EMPTY,
                (m, o) -> verify(m.playerState()).handleReportAltarStrawSolder(any(), any())),
            c("AskAttack", (m, o) -> new AskAttackMessageHandler(m.combat()), EMPTY,
                (m, o) -> verify(m.combat()).handlePlayerAttack(any(), any(), any())),
            c("AskAutoAttack", (m, o) -> new AskAutoAttackMessageHandler(m.combat()), EMPTY,
                (m, o) -> verify(m.combat()).handlePlayerAttack(any(), any(), any())));
    }

    private static DispatchCase c(String name,
        BiFunction<ServiceMocks, BattleMessageOutbound, BattleMessageHandler> factory,
        byte[] payload,
        BiConsumer<ServiceMocks, BattleMessageOutbound> verify) {
        return new DispatchCase(name, factory, payload, verify);
    }
}
