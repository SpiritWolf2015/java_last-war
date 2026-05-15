package com.gzc.just.play.last.war.sceneserver.battle.handler;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.move.MoveRejectStateSyncService;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleCommandExecutor;


import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.recovery.BattleRecoveryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;

import com.gzc.just.play.last.war.sceneserver.battle.world.HeroRuntime;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("AskBuyRebornHero 资源语义闭环")
class VirtualThreadBattleMessageHandlerRebornTest {

    @Mock
    private BattleService battleService;
    @Mock
    private EnhancedBattleSessionManager enhancedBattleSessionManager;
    @Mock
    private BattleInfo battleInfo;
    @Mock
    private BattleSession battleSession;

    private VirtualThreadBattleMessageHandler handler;

    @BeforeEach
    void setUp() {
        handler = new VirtualThreadBattleMessageHandler();
        ReflectionTestUtils.setField(handler, "battleService", (Object) battleService);
        ReflectionTestUtils.setField(handler, "enhancedBattleSessionManager", (Object) enhancedBattleSessionManager);

        BattleCommandExecutor battleCommandExecutor = new BattleCommandExecutor();
        ReflectionTestUtils.setField(battleCommandExecutor, "battleService", battleService);
        ReflectionTestUtils.setField(battleCommandExecutor, "enhancedBattleSessionManager", enhancedBattleSessionManager);

        BattleRecoveryAppService battleRecoveryAppService = new BattleRecoveryAppService();
        ReflectionTestUtils.setField(battleRecoveryAppService, "battleCommandExecutor", battleCommandExecutor);
        ReflectionTestUtils.setField(battleRecoveryAppService, "enhancedBattleSessionManager", enhancedBattleSessionManager);
        ReflectionTestUtils.setField(handler, "battleRecoveryAppService", battleRecoveryAppService);


        MoveRejectStateSyncService moveRejectStateSyncService = new MoveRejectStateSyncService();
        ReflectionTestUtils.setField(moveRejectStateSyncService, "enhancedBattleSessionManager", enhancedBattleSessionManager);
        ReflectionTestUtils.setField(handler, "moveRejectStateSyncService", moveRejectStateSyncService);

        when(battleInfo.getBattleId()).thenReturn(101L);


        when(battleService.getUserBattle(1L)).thenReturn(battleInfo);
        when(enhancedBattleSessionManager.getBattleSession(101L)).thenReturn(battleSession);

    }

    @Test
    @DisplayName("死亡英雄钻石足够时应复活并扣减 diamondUsed/复活次数")
    void buyRebornHeroShouldConsumeDiamondAndRebornCountOnSuccess() throws Exception {
        Hero hero = new Hero(1001L, 1L, 13001, "H", "P", GameObjectCamp.CAMP_1, 1000, 200);
        when(battleSession.getBattleId()).thenReturn(101L);
        when(enhancedBattleSessionManager.sendToUser(anyLong(), anyInt(), any(byte[].class))).thenReturn(true);

        hero.setPosX(88.0);

        hero.setPosY(0.0);
        hero.setPosZ(99.0);
        hero.setVipLevel(1);
        hero.setGems(20);
        hero.die();
        assertTrue(hero.isDead());

        when(battleSession.getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(battleSession.getUnit(1001L)).thenReturn(hero);
        when(battleSession.getHeroRuntime(1001L)).thenReturn(new HeroRuntime(1001L, GameObjectCamp.CAMP_1.getCode(), 13001, 10, 20, 45));

        ArgumentCaptor<BattleCommand> commandCaptor = ArgumentCaptor.forClass(BattleCommand.class);
        when(battleSession.submitCommand(commandCaptor.capture())).thenReturn(true);

        handler.handleBuyRebornHero(1L);

        BattleCommand cmd = commandCaptor.getValue();
        assertNotNull(cmd, "应提交 battle command");
        cmd.execute(battleSession);

        assertTrue(hero.isAlive());
        assertFalse(hero.isDead());
        assertEquals(1000, hero.getCurrentHealth());
        assertEquals(200, hero.getCurrentMana());
        assertEquals(10.0, hero.getPosX());
        assertEquals(20.0, hero.getPosZ());
        assertEquals(Hero.VIP_FIRST_BUY_REBORN_COST, hero.getDiamondUsed());
        assertEquals(Hero.BASE_REBORN_TIMES - 1, hero.getHeroRebornTimes());
        assertEquals(2, hero.getBuyRebornTimes());

        verify(battleSession).updateHeroPos(1001L, 10, 20, 45);
        verify(battleSession).notifyHeroInfoChanged(1001L);
        verify(enhancedBattleSessionManager).sendToUser(eq(1L), eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroReborn_VALUE), any(byte[].class));
        verify(enhancedBattleSessionManager).sendToUser(eq(1L), eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyBuyRebornSuccess_VALUE), any(byte[].class));
        verify(enhancedBattleSessionManager).broadcastToBattle(eq(101L), any(), eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyGameObjectFreeState_VALUE));
    }

    @Test
    @DisplayName("钻石不足时不应复活也不应扣费")
    void buyRebornHeroShouldRejectWhenDiamondNotEnough() throws Exception {
        Hero hero = new Hero(1001L, 1L, 13001, "H", "P", GameObjectCamp.CAMP_1, 1000, 200);
        hero.setGems(0);
        hero.die();
        assertTrue(hero.isDead());

        when(battleSession.getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(battleSession.getUnit(1001L)).thenReturn(hero);

        ArgumentCaptor<BattleCommand> commandCaptor = ArgumentCaptor.forClass(BattleCommand.class);
        when(battleSession.submitCommand(commandCaptor.capture())).thenReturn(true);

        handler.handleBuyRebornHero(1L);

        BattleCommand cmd = commandCaptor.getValue();
        assertNotNull(cmd, "应提交 battle command");
        cmd.execute(battleSession);

        assertTrue(hero.isDead());
        assertEquals(0, hero.getDiamondUsed());
        assertEquals(Hero.BASE_REBORN_TIMES, hero.getHeroRebornTimes());
        assertEquals(1, hero.getBuyRebornTimes());

        verify(battleSession, never()).updateHeroPos(anyLong(), anyInt(), anyInt(), anyInt());
        verify(battleSession, never()).notifyHeroInfoChanged(1001L);
        verify(enhancedBattleSessionManager, never()).sendToUser(eq(1L), eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroReborn_VALUE), any(byte[].class));
        verify(enhancedBattleSessionManager, never()).sendToUser(eq(1L), eq(GSToGC.MsgID.eMsgToGCFromGS_NotifyBuyRebornSuccess_VALUE), any(byte[].class));
    }
}
