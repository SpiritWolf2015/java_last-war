package com.gzc.just.play.last.war.centralserver.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.battle.model.Battle;
import com.gzc.just.play.last.war.centralserver.match.mgr.MatchMgr;
import com.gzc.just.play.last.war.centralserver.service.UserStatusService;
import com.gzc.just.play.last.war.centralserver.user.BattleState;
import com.gzc.just.play.last.war.centralserver.user.BattleType;
import com.gzc.just.play.last.war.centralserver.user.model.User;

/**
 * 对齐 C++ {@code CCSBattle::ReCreateMatch()}（{@code CSBattle.cpp:451-469}）：
 * 孤儿匹配战被清除时，在线玩家回「匹配/等待」，离线玩家回「空闲/空闲」。
 */
@DisplayName("BattleManager：孤儿战斗的玩家状态回收")
class BattleManagerMatchRecyclerTest {

    @Test
    @DisplayName("在线玩家回 Match/Wait")
    void onlinePlayerBackToMatchWait() {
        UserStatusService userService = mock(UserStatusService.class);
        User user = new User();
        user.getBattleInfo().changeTypeWithState(BattleType.Match, BattleState.Play);
        when(userService.getUserInfoObject(101L)).thenReturn(user);
        when(userService.isUserOnline(101L)).thenReturn(true);

        BattleManager manager = managerWith(userService, null);
        putBattle(manager, 9001L, BattleType.Match, 101L);

        assertTrue(manager.removeOrphanBattle(9001L));
        assertEquals(BattleType.Match, user.getBattleInfo().getBattleType());
        assertEquals(BattleState.Wait, user.getBattleInfo().getBattleState(), "在线玩家回到等待态，可再次匹配");
    }

    @Test
    @DisplayName("离线玩家清空战斗状态（对齐 C++ OnFinish 的 Clear(2)）")
    void offlinePlayerBackToFree() {
        UserStatusService userService = mock(UserStatusService.class);
        User user = new User();
        user.getBattleInfo().changeTypeWithState(BattleType.Match, BattleState.Play);
        when(userService.getUserInfoObject(202L)).thenReturn(user);
        when(userService.isUserOnline(202L)).thenReturn(false);

        BattleManager manager = managerWith(userService, null);
        putBattle(manager, 9002L, BattleType.Match, 202L);

        assertTrue(manager.removeOrphanBattle(9002L));
        assertEquals(BattleType.Free, user.getBattleInfo().getBattleType());
        assertEquals(BattleState.Free, user.getBattleInfo().getBattleState());
    }

    @Test
    @DisplayName("非匹配类型的孤儿战斗不动玩家状态")
    void nonMatchBattleKeepsPlayerState() {
        UserStatusService userService = mock(UserStatusService.class);
        User user = new User();
        user.getBattleInfo().changeTypeWithState(BattleType.Room, BattleState.Play);
        when(userService.getUserInfoObject(303L)).thenReturn(user);

        BattleManager manager = managerWith(userService, null);
        putBattle(manager, 9003L, BattleType.Room, 303L);

        assertTrue(manager.removeOrphanBattle(9003L));
        assertEquals(BattleType.Room, user.getBattleInfo().getBattleType(), "房间类型不在本次对齐范围内");
        assertEquals(BattleState.Play, user.getBattleInfo().getBattleState());
    }

    @Test
    @DisplayName("类型未登记时跳过回收")
    void unknownTypeSkipsRecycle() {
        UserStatusService userService = mock(UserStatusService.class);
        User user = new User();
        user.getBattleInfo().changeTypeWithState(BattleType.Match, BattleState.Play);
        when(userService.getUserInfoObject(404L)).thenReturn(user);

        BattleManager manager = managerWith(userService, null);
        putBattle(manager, 9004L, null, 404L);

        assertTrue(manager.removeOrphanBattle(9004L));
        assertEquals(BattleState.Play, user.getBattleInfo().getBattleState(), "未登记类型不回收");
    }

    @Test
    @DisplayName("玩家信息不可得时不抛异常且清除仍成功")
    void missingUserDoesNotBreakRemoval() {
        UserStatusService userService = mock(UserStatusService.class);
        when(userService.getUserInfoObject(505L)).thenReturn(null);

        BattleManager manager = managerWith(userService, mock(MatchMgr.class));
        putBattle(manager, 9005L, BattleType.Match, 505L);

        assertTrue(manager.removeOrphanBattle(9005L));
        assertFalse(manager.removeOrphanBattle(9005L), "重复清除返回 false");
    }

    private static BattleManager managerWith(UserStatusService userService, MatchMgr matchMgr) {
        BattleManager manager = new BattleManager();
        inject(manager, "userService", userService);
        inject(manager, "matchMgr", matchMgr);
        return manager;
    }

    @SuppressWarnings("unchecked")
    private static void putBattle(BattleManager manager, long battleId, BattleType type, long playerId) {
        Battle battle = new Battle();
        battle.setBattleId(battleId);
        battle.setBattleType(type);
        battle.addPlayer(playerId);
        Map<Long, Battle> battleMap = (Map<Long, Battle>) getField(manager, "battleMap");
        battleMap.put(battleId, battle);
    }

    private static <T> T getField(Object target, String fieldName) {
        try {
            Field field = target.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            return (T) field.get(target);
        } catch (Exception e) {
            throw new RuntimeException("Failed to get field: " + fieldName, e);
        }
    }

    private static void inject(Object target, String fieldName, Object value) {
        try {
            Field field = target.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            field.set(target, value);
        } catch (Exception e) {
            throw new RuntimeException("Failed to inject field: " + fieldName, e);
        }
    }
}
