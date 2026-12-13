package com.gzc.just.play.last.war.sceneserver.battle.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.common.compat.ReflectionTestUtils;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.move.MoveRejectStateSyncService;
import com.gzc.just.play.last.war.sceneserver.battle.recovery.BattleRecoveryMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleNotifyService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleRecoveryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleCommandExecutor;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroRuntime;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.HeroConsts;

@ExtendWith(MockitoExtension.class)
@DisplayName("AskBuyRebornHero 资源语义闭环")
class RebornTest {

    @Mock
    private BattleService battleService;

    @Mock
    private EnhancedBattleSessionManager enhancedBattleSessionManager;

    @Mock
    private BattleInfo battleInfo;

    @Mock(answer = org.mockito.Answers.RETURNS_DEEP_STUBS)
    private BattleSession battleSession;

    @Mock
    private BattleNotifyService notifyService;

    /** 批 4 迁出的回生消息服务。 */
    private BattleRecoveryMessageService recoveryHandler;

    @BeforeEach
    void setUp() {
        lenient().when(battleSession.notifyService()).thenReturn(notifyService);

        BattleCommandExecutor battleCommandExecutor = new BattleCommandExecutor();
        ReflectionTestUtils.setField(battleCommandExecutor, "battleService", battleService);
        ReflectionTestUtils.setField(battleCommandExecutor, "enhancedBattleSessionManager",
            enhancedBattleSessionManager);

        BattleRecoveryAppService battleRecoveryAppService = new BattleRecoveryAppService();
        ReflectionTestUtils.setField(battleRecoveryAppService, "battleCommandExecutor", battleCommandExecutor);
        recoveryHandler = new BattleRecoveryMessageService(battleRecoveryAppService);

        MoveRejectStateSyncService moveRejectStateSyncService =
            new MoveRejectStateSyncService(enhancedBattleSessionManager);
        lenient().when(battleSession.getMoveRejectStateSyncService()).thenReturn(moveRejectStateSyncService);

        when(battleInfo.getBattleId()).thenReturn(101L);

        when(battleService.getUserBattle(1L)).thenReturn(battleInfo);
        when(enhancedBattleSessionManager.getBattleSession(101L)).thenReturn(battleSession);

    }

    @Test
    @DisplayName("死亡英雄钻石足够时应复活并扣减 diamondUsed/复活次数")
    void buyRebornHeroShouldConsumeDiamondAndRebornCountOnSuccess() throws Exception {
        Hero hero = new Hero(1001L, 1L, 13001, "H", "P", GameObjectCamp.CAMP_1, 1000, 200);
        lenient().when(battleSession.getCapabilityBundle().getBattleId()).thenReturn(101L);

        hero.setPosX(88.0);

        hero.setPosY(0.0);
        hero.setPosZ(99.0);
        hero.setVipLevel(1);
        hero.setGems(20);
        new GameUnitQueryService().getCombatAccess(hero).die(hero);
        assertTrue(hero.isDead());

        when(battleSession.getCapabilityBundle().getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(battleSession.getCapabilityBundle().getUnit(1001L)).thenReturn(hero);
        when(battleSession.getCapabilityBundle().getHeroRuntime(1001L))
            .thenReturn(new HeroRuntime(1001L, GameObjectCamp.CAMP_1.getCode(), 13001, 10, 20, 45));

        ArgumentCaptor<BattleCommand> commandCaptor = ArgumentCaptor.forClass(BattleCommand.class);
        when(battleSession.submitCommand(commandCaptor.capture())).thenReturn(true);

        recoveryHandler.handleBuyRebornHero(1L);

        BattleCommand cmd = commandCaptor.getValue();
        assertNotNull(cmd, "应提交 battle command");
        cmd.execute(battleSession);

        assertTrue(hero.isAlive());
        assertFalse(hero.isDead());
        assertEquals(1000, hero.getCurrentHealth());
        assertEquals(200, hero.getCurrentMana());
        assertEquals(10.0, hero.getPosX());
        assertEquals(20.0, hero.getPosZ());
        assertEquals(HeroConsts.VIP_FIRST_BUY_REBORN_COST, hero.getDiamondUsed());
        assertEquals(HeroConsts.BASE_REBORN_TIMES - 1, hero.getHeroRebornTimes());
        assertEquals(2, hero.getBuyRebornTimes());

        verify(battleSession.getCapabilityBundle()).updateHeroPos(1001L, 10, 20, 45);
        verify(battleSession.getCapabilityBundle()).notifyHeroInfoChanged(1001L);
        verify(notifyService).notifyHeroReborn(1001L);
        verify(notifyService).notifyBuyRebornSuccess(1001L);
    }

    @Test
    @DisplayName("钻石不足时不应复活也不应扣费")
    void buyRebornHeroShouldRejectWhenDiamondNotEnough() throws Exception {
        Hero hero = new Hero(1001L, 1L, 13001, "H", "P", GameObjectCamp.CAMP_1, 1000, 200);
        hero.setGems(0);
        new GameUnitQueryService().getCombatAccess(hero).die(hero);
        assertTrue(hero.isDead());

        when(battleSession.getCapabilityBundle().getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(battleSession.getCapabilityBundle().getUnit(1001L)).thenReturn(hero);

        ArgumentCaptor<BattleCommand> commandCaptor = ArgumentCaptor.forClass(BattleCommand.class);
        when(battleSession.submitCommand(commandCaptor.capture())).thenReturn(true);

        recoveryHandler.handleBuyRebornHero(1L);

        BattleCommand cmd = commandCaptor.getValue();
        assertNotNull(cmd, "应提交 battle command");
        cmd.execute(battleSession);

        assertTrue(hero.isDead());
        assertEquals(0, hero.getDiamondUsed());
        assertEquals(HeroConsts.BASE_REBORN_TIMES, hero.getHeroRebornTimes());
        assertEquals(1, hero.getBuyRebornTimes());

        verify(battleSession.getCapabilityBundle(), never()).updateHeroPos(anyLong(), anyInt(), anyInt(), anyInt());
        verify(battleSession.getCapabilityBundle(), never()).notifyHeroInfoChanged(1001L);
        verify(notifyService, never()).notifyHeroReborn(1001L);
        verify(notifyService, never()).notifyBuyRebornSuccess(1001L);
    }
}
