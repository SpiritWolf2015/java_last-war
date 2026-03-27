package com.gzc.just.play.last.war.sceneserver.battle.handler;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.skill.SkillState;

import org.junit.jupiter.api.BeforeEach;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Buy/Use/Absorb 消息处理最小闭环")
class VirtualThreadBattleMessageHandlerGoodsAbsorbTest {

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
        ReflectionTestUtils.setField(handler, "battleService", battleService);
        ReflectionTestUtils.setField(handler, "enhancedBattleSessionManager", enhancedBattleSessionManager);

        lenient().when(battleInfo.getBattleId()).thenReturn(101L);
        lenient().when(battleService.getUserBattle(1L)).thenReturn(battleInfo);
        lenient().when(enhancedBattleSessionManager.getBattleSession(101L)).thenReturn(battleSession);
    }

    @Test
    @DisplayName("AskBuyGoods：应按 GoodsCfg 扣真实 CP、写入物品槽并同步 CurCP")
    void buyGoodsShouldConsumeRealCpAndUpdateGoodsSlotInBattleCommand() throws Exception {

        Hero hero = new Hero(1001L, 1L, 13001, "H", "P", GameObjectCamp.RED, 1000, 200);
        hero.setPersonalCp(3);

        UnitConfigManager.GoodsBuyConfig goodsCfg = new UnitConfigManager.GoodsBuyConfig();
        goodsCfg.cpCostType = UnitConfigManager.GoodsCostType.PERSONAL.getCode();
        goodsCfg.cpCost = 2;
        UnitConfigManager.getInstance().registerGoodsBuyConfig(5566, goodsCfg);

        when(battleSession.getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(battleSession.getUnit(1001L)).thenReturn(hero);

        ArgumentCaptor<BattleCommand> commandCaptor = ArgumentCaptor.forClass(BattleCommand.class);
        when(battleSession.submitCommand(commandCaptor.capture())).thenReturn(true);

        handler.handleBuyGoods(1L, 5566);

        BattleCommand cmd = commandCaptor.getValue();
        assertNotNull(cmd, "应提交 battle command");
        cmd.execute(battleSession);

        assertEquals(5566, hero.getGoodsSkillIdAt(0));
        assertEquals(1, hero.getGoodsCountAt(0));
        assertEquals(1, hero.getPersonalCp());
        verify(battleSession).notifyCurCp(1001L, 1, 0);
        verify(battleSession).notifyHeroInfoChanged(1001L);
    }


    @Test
    @DisplayName("AskUseGoods：应在 battle command 执行时触发技能链路，避免外层异步竞态")
    void useGoodsShouldTriggerAttackWhenCommandExecutes() throws Exception {

        Hero hero = new Hero(1001L, 1L, 13001, "H", "P", GameObjectCamp.RED, 1000, 200);
        hero.setGoodsSlot(2, 9001, 2);

        when(battleSession.getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(battleSession.getUnit(1001L)).thenReturn(hero);

        ArgumentCaptor<BattleCommand> commandCaptor = ArgumentCaptor.forClass(BattleCommand.class);
        when(battleSession.submitCommand(commandCaptor.capture())).thenReturn(true);

        VirtualThreadBattleMessageHandler spyHandler = spy(handler);
        doNothing().when(spyHandler).handlePlayerAttack(1L, 0L, 9001);

        spyHandler.handleUseGoods(1L, 2);

        verify(spyHandler, never()).handlePlayerAttack(1L, 0L, 9001);

        BattleCommand cmd = commandCaptor.getValue();
        assertNotNull(cmd, "应提交 battle command");
        cmd.execute(battleSession);

        verify(spyHandler).handlePlayerAttack(1L, 0L, 9001);
        assertEquals(1, hero.getGoodsCountAt(2));
        verify(battleSession).notifyHeroInfoChanged(1001L);
    }

    @Test
    @DisplayName("AskAbsorbMonster：应扣真实 CP、写吸附技能并消费锁定野怪")
    void absorbMonsterShouldConsumeLockedMonster() throws Exception {

        Hero hero = new Hero(1001L, 1L, 13001, "H", "P", GameObjectCamp.RED, 1000, 200);
        hero.setPersonalCp(5);
        NPC monster = new NPC(2001L, 33001, "M", GameObjectCamp.MONSTER, 500, 0, 10, 5, 3) {
            @Override
            protected void processAI(long currentTime, long deltaTime) {
            }
        };

        UnitConfigManager.UnitConfig npcCfg = new UnitConfigManager.UnitConfig();
        npcCfg.absorbConsumeCp = 3;
        npcCfg.absorbSkillId = 93001;
        UnitConfigManager.getInstance().registerNpcConfig(33001, npcCfg);

        when(battleSession.getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(battleSession.getUnit(1001L)).thenReturn(hero);
        when(battleSession.getLockedTarget(1L)).thenReturn(2001L);
        when(battleSession.getUnit(2001L)).thenReturn(monster);

        ArgumentCaptor<BattleCommand> commandCaptor = ArgumentCaptor.forClass(BattleCommand.class);
        when(battleSession.submitCommand(commandCaptor.capture())).thenReturn(true);

        handler.handleAbsorbMonster(1L, 1);

        BattleCommand cmd = commandCaptor.getValue();
        assertNotNull(cmd, "应提交 battle command");
        cmd.execute(battleSession);

        assertEquals(33001, hero.getAbsorbMonsterTypeId(1));
        assertEquals(93001, hero.getAbsorbSkillId(1));
        assertEquals(2, hero.getPersonalCp());
        verify(battleSession).unregisterUnit(2001L, "ask-absorb-monster");
        verify(battleSession).notifyCurCp(1001L, 2, 0);
        verify(battleSession).notifyHeroInfoChanged(1001L);
    }

    @Test
    @DisplayName("AskGasExplosion：满 Fury 时应进入怒气运行态并清空代理值")
    void gasExplosionShouldEnterFuryRunStateWhenFuryFull() throws Exception {
        Hero hero = new Hero(1001L, 1L, 13001, "H", "P", GameObjectCamp.RED, 1000, 100);
        hero.setCurrentMana(100);
        hero.setSkillSyncState(SkillState.USING, 99001, 2001L);

        when(battleSession.getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(battleSession.getUnit(1001L)).thenReturn(hero);

        ArgumentCaptor<BattleCommand> commandCaptor = ArgumentCaptor.forClass(BattleCommand.class);
        when(battleSession.submitCommand(commandCaptor.capture())).thenReturn(true);

        handler.handleGasExplosion(1L);

        BattleCommand cmd = commandCaptor.getValue();
        assertNotNull(cmd, "应提交 battle command");
        cmd.execute(battleSession);

        assertEquals(100, hero.getCurrentMana(), "独立 Fury runtime 不应再误消费 MP");
        assertEquals(0, hero.getCurrentFuryValue());
        assertEquals(Hero.FURY_STATE_RUN, hero.getFuryState());
        assertEquals(SkillState.FREE, hero.getSkillSyncState());
        assertEquals(true, hero.isFuryRunState());
        verify(battleSession).notifyHeroInfoChanged(1001L);
    }

    @Test
    @DisplayName("Hero Fury：18 秒运行态结束后应回到 NullState 并清空 FuryValue")
    void furyRunStateShouldTimeoutAfter18Seconds() {
        Hero hero = new Hero(1001L, 1L, 13001, "H", "P", GameObjectCamp.RED, 1000, 100);
        hero.setCurrentFuryValue(100);

        long start = 10_000L;
        assertEquals(true, hero.tryEnterFuryRunState(start));
        assertEquals(false, hero.checkFuryRunTimeout(start + Hero.FURY_RUN_DURATION_MS - 1));
        assertEquals(true, hero.isFuryRunState());

        assertEquals(true, hero.checkFuryRunTimeout(start + Hero.FURY_RUN_DURATION_MS));
        assertEquals(0, hero.getCurrentFuryValue());
        assertEquals(Hero.FURY_STATE_NULL, hero.getFuryState());
        assertEquals(false, hero.isFuryRunState());
    }

    @Test
    @DisplayName("Hero Fury：入场重置应清空 FuryValue/State")
    void resetFuryOnEnterBattleShouldClearFuryValueAndState() {
        Hero hero = new Hero(1001L, 1L, 13001, "H", "P", GameObjectCamp.RED, 1000, 100);
        hero.setCurrentFuryValue(100);
        hero.setFuryRunState(true);
        hero.setSkillSyncState(SkillState.USING, 99001, 2001L);

        hero.resetFuryOnEnterBattle();

        assertEquals(0, hero.getCurrentFuryValue());
        assertEquals(Hero.FURY_STATE_NULL, hero.getFuryState());
        assertEquals(false, hero.isFuryRunState());
        assertEquals(SkillState.FREE, hero.getSkillSyncState());
    }

    @Test
    @DisplayName("AskGasExplosion：Fury 未满时不应进入怒气运行态")
    void gasExplosionShouldIgnoreWhenFuryNotFull() throws Exception {
        Hero hero = new Hero(1001L, 1L, 13001, "H", "P", GameObjectCamp.RED, 1000, 100);
        hero.setCurrentMana(40);
        hero.setSkillSyncState(SkillState.USING, 99001, 2001L);

        when(battleSession.getPlayerHeroObjGuid(1L)).thenReturn(1001L);
        when(battleSession.getUnit(1001L)).thenReturn(hero);

        ArgumentCaptor<BattleCommand> commandCaptor = ArgumentCaptor.forClass(BattleCommand.class);
        when(battleSession.submitCommand(commandCaptor.capture())).thenReturn(true);

        handler.handleGasExplosion(1L);

        BattleCommand cmd = commandCaptor.getValue();
        assertNotNull(cmd, "应提交 battle command");
        cmd.execute(battleSession);

        assertEquals(40, hero.getCurrentMana());
        assertEquals(SkillState.USING, hero.getSkillSyncState());
        assertEquals(false, hero.isFuryRunState());
        verify(battleSession, never()).notifyFuryStateChanged(1001L);
        verify(battleSession, never()).notifyFuryValueChanged(1001L);
        verify(battleSession, never()).notifyHeroInfoChanged(1001L);

    }

}

