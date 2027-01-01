package com.gzc.just.play.last.war.sceneserver.battle.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.gzc.just.play.last.war.common.connection.ConnectionServerType;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMathService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.HeroServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.UserNetInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePhaseContextAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryServices;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitTableDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.QuerySupport;
import com.gzc.just.play.last.war.sceneserver.battle.world.SkillStateAccessImpl;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.HeroConsts;
import com.gzc.just.play.last.war.sceneserver.gs.GateServerManager;
import com.gzc.just.play.last.war.sceneserver.process.BattleService;
import com.gzc.just.play.last.war.sceneserver.process.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleInfoQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleStateQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleUserInfoQueryDao;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessHeroQueryDao;

@DisplayName("BattleService：FinishBattle 结果上报")
class BattleServiceFinishBattleReportTest {

    private static void setField(Object target, String fieldName, Object value) {
        try {
            Field f = target.getClass().getDeclaredField(fieldName);
            f.setAccessible(true);
            f.set(target, value);
        } catch (Exception e) {
            throw new RuntimeException("Failed to set field: " + fieldName, e);
        }
    }

    private static Object invoke(Object target, String methodName, Class<?>[] parameterTypes, Object... args) {
        try {
            Method method = target.getClass().getDeclaredMethod(methodName, parameterTypes);
            method.setAccessible(true);
            return method.invoke(target, args);
        } catch (Exception e) {
            throw new RuntimeException("Failed to invoke method: " + methodName, e);
        }
    }

    @Test
    @DisplayName("finishBattle：应在清理前向 Central 上报 FinishBattle 结果快照")
    void finishBattleShouldReportToCentralBeforeCleanup() {
        BattleService svc = new BattleService();

        EnhancedBattleSessionManager mgr = mock(EnhancedBattleSessionManager.class);
        GateServerManager gateServerManager = mock(GateServerManager.class);
        ServerConnectionManager serverConnectionManager = mock(ServerConnectionManager.class);
        BattlePhaseContextAccess context = mock(BattlePhaseContextAccess.class);
        lenient().when(context.gameUnitWriteAccess()).thenReturn(new GameUnitWriteDao(
            new SkillStateAccessImpl()));
        lenient().when(context.gameUnitTableAccess()).thenReturn(new GameUnitTableDao());

        setField(svc, "enhancedBattleSessionManager", mgr);
        setField(svc, "heroServiceAccess", HeroServices.SERVICE);
        setField(svc, "battleValueFactoryAccess", BattleValueFactoryServices.DAO);
        setField(svc, "battleUserInfoAccess", BattleUserInfoServices.SERVICE);
        setField(svc, "battleInfoAccess", BattleInfoServices.SERVICE);
        setField(svc, "userNetInfoService", new UserNetInfoService());
        setField(svc, "gateServerManager", gateServerManager);
        setField(svc, "processBattleUserInfoQueryDao", new ProcessBattleUserInfoQueryDao());
        setField(svc, "processBattleStateQueryDao", new ProcessBattleStateQueryDao());
        setField(svc, "battleMathService", new BattleMathService(BattleValueFactoryServices.DAO));
        setField(svc, "processHeroQueryDao", new ProcessHeroQueryDao());
        setField(svc, "processBattleInfoQueryDao", new ProcessBattleInfoQueryDao());
        setField(svc, "serverConnectionManager", serverConnectionManager);

        long battleId = 88L;
        long userId = 1001L;
        long heroObjGuid = 70001L;
        long now = System.currentTimeMillis();

        BattleInfo battle = new BattleInfo();
        battle.setBattleId(battleId);
        BattleInfoServices.SERVICE.setStatus(battle, BattleState.IN_PROGRESS);
        battle.setWinnerTeamId(2);
        battle.setStartTime(now - 12_000L);

        BattleUserInfo userInfo = new BattleUserInfo();
        userInfo.setBattleId(battleId);
        userInfo.setUserId(userId);
        userInfo.setCharacterTypeId(11001);
        userInfo.setRunePage(3);
        userInfo.setKills(4);
        userInfo.setDeaths(2);
        userInfo.setAssists(1);
        userInfo.setDestroyBuildingCount(2);
        userInfo.setLastHitCount(5);
        BattleUserInfoServices.SERVICE.setIsObserver(userInfo, false);
        battle.getPlayerInfos().put(userId, userInfo);

        Hero hero = new Hero(heroObjGuid, userId, 11001, "Hero_11001", "tester", GameObjectCamp.CAMP_1, 1000, 100);
        hero.setLevel(7);
        hero.setGold(500);
        assertTrue(QuerySupport.unitQuery().getBehaviorAccess(hero).spendGold(hero, 120));
        hero.setGems(10);
        QuerySupport.unitQuery().getBehaviorAccess(hero).applyBuyRebornSuccess(hero,
            HeroConsts.FIRST_BUY_REBORN_COST);

        when(mgr.queryUserNetSnapshot(userId)).thenReturn(null);
        when(context.resolveHeroObjGuid(any(BattleUserInfo.class))).thenReturn(heroObjGuid);
        when(context.getUnit(heroObjGuid)).thenReturn(hero);

        doAnswer(inv -> {
            java.util.function.Consumer<Boolean> cb = inv.getArgument(3);
            cb.accept(true);
            return null;
        }).when(serverConnectionManager).trySendMsg(
            eq(ConnectionServerType.CENTRAL_SERVER),
            eq(SSToCS.MsgID.eMsgToCSFromSS_FinishBattle_VALUE),
            any(), any());

        invoke(svc, "finishBattle", new Class<?>[]{BattleInfo.class, long.class, int.class,
            String.class, BattlePhaseContextAccess.class}, battle, now, 2, "unitTest", context);

        verify(mgr).endBattle(battleId);
        ArgumentCaptor<Object> payloadCaptor = ArgumentCaptor.forClass(Object.class);
        verify(serverConnectionManager).trySendMsg(
            eq(ConnectionServerType.CENTRAL_SERVER),
            eq(SSToCS.MsgID.eMsgToCSFromSS_FinishBattle_VALUE),
            payloadCaptor.capture(), any());
        Object payload = payloadCaptor.getValue();
        assertInstanceOf(SSToCS.FinishBattle.class, payload);

        SSToCS.FinishBattle finishBattle = (SSToCS.FinishBattle) payload;
        assertEquals(battleId, finishBattle.getBattleid());
        assertEquals(2, finishBattle.getWinGrpID());
        assertEquals(1, finishBattle.getBattelUserDataListCount());

        SSToCS.FinishBattle.BattleUserData userData = finishBattle.getBattelUserDataList(0);
        assertEquals(userId, userData.getGuid());
        assertEquals(heroObjGuid, userData.getHeroguid());
        assertEquals(11001, userData.getHeroid());
        assertEquals(3, userData.getRunepage());
        assertEquals(4, userData.getHerokills());
        assertEquals(2, userData.getDeadtimes());
        assertEquals(2, userData.getDestorybuilding());
        assertEquals(HeroConsts.FIRST_BUY_REBORN_COST, userData.getDiamondused());
        assertEquals(120L, userData.getGoldused());
        assertEquals(5, userData.getLasthitnum());
        assertEquals(1, userData.getAsskillnum());
        assertEquals(7, userData.getHerolv());
        assertTrue(userData.getIfEnd());
    }
}
