package com.gzc.just.play.last.war.centralserver.battle;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.battle.model.Battle;
import com.gzc.just.play.last.war.centralserver.service.UserStatusService;
import com.gzc.just.play.last.war.centralserver.user.BattleState;
import com.gzc.just.play.last.war.centralserver.user.BattleType;
import com.gzc.just.play.last.war.centralserver.user.model.User;

/**
 * 对齐 C++ {@code CCSBattle::Start()} / {@code OnCreate()} 的三态推进：
 * Wait → Async（下发建战前）→ Play（SS 确认成功），以及失败回滚。
 */
@DisplayName("BattleManager：建战期间玩家战斗状态推进与回滚")
class BattleManagerBattleStateProgressionTest {

    @Test
    @DisplayName("下发前推进到 Async 并写入 battleId")
    void asyncBeforeCreateBattle() {
        User user = user(101L);
        user.getBattleInfo().changeTypeWithState(BattleType.Match, BattleState.Wait);
        BattleManager manager = managerWith(user, 101L);
        putBattle(manager, 7001L, 101L);

        manager.markPlayersAsync(7001L);

        assertEquals(BattleState.Async, user.getBattleInfo().getBattleState());
        assertEquals(7001L, user.getBattleInfo().getBattleId());
    }

    @Test
    @DisplayName("SS 确认成功后推进到 Play")
    void playAfterCreateBattleResponse() {
        User user = user(202L);
        user.getBattleInfo().changeTypeWithState(BattleType.Match, BattleState.Async);
        user.getBattleInfo().changeBattleId(7002L);
        BattleManager manager = managerWith(user, 202L);
        putBattle(manager, 7002L, 202L);

        manager.markPlayersInBattle(7002L);

        assertEquals(BattleState.Play, user.getBattleInfo().getBattleState());
        assertEquals(7002L, user.getBattleInfo().getBattleId());
    }

    @Test
    @DisplayName("失败回滚到大厅（Free/Free）且 battleId 归零，对齐 C++ Abort 的 Clear(1)")
    void rollbackClearsBattleId() {
        User user = user(303L);
        user.getBattleInfo().changeTypeWithState(BattleType.Match, BattleState.Async);
        user.getBattleInfo().changeBattleId(7003L);
        BattleManager manager = managerWith(user, 303L);
        putBattle(manager, 7003L, 303L);

        manager.rollbackPlayersToLobby(7003L);

        assertEquals(BattleType.Free, user.getBattleInfo().getBattleType());
        assertEquals(BattleState.Free, user.getBattleInfo().getBattleState());
        assertEquals(0L, user.getBattleInfo().getBattleId());
    }

    @Test
    @DisplayName("战斗不存在时不动任何玩家")
    void missingBattleDoesNothing() {
        User user = user(404L);
        user.getBattleInfo().changeTypeWithState(BattleType.Match, BattleState.Wait);
        BattleManager manager = managerWith(user, 404L);

        assertDoesNotThrow(() -> manager.markPlayersAsync(7999L));
        assertDoesNotThrow(() -> manager.markPlayersInBattle(7999L));
        assertDoesNotThrow(() -> manager.rollbackPlayersToLobby(7999L));
        assertEquals(BattleState.Wait, user.getBattleInfo().getBattleState());
    }

    @Test
    @DisplayName("玩家信息不可得时不抛异常")
    void missingUserDoesNotThrow() {
        UserStatusService userService = mock(UserStatusService.class);
        when(userService.getUserInfoObject(505L)).thenReturn(null);
        BattleManager manager = new BattleManager();
        inject(manager, "userService", userService);
        putBattle(manager, 7005L, 505L);

        assertDoesNotThrow(() -> manager.markPlayersAsync(7005L));
        assertDoesNotThrow(() -> manager.markPlayersInBattle(7005L));
        assertDoesNotThrow(() -> manager.rollbackPlayersToLobby(7005L));
    }

    private static User user(long userId) {
        User user = new User();
        user.setUserId(userId);
        return user;
    }

    private static BattleManager managerWith(User user, long userId) {
        UserStatusService userService = mock(UserStatusService.class);
        when(userService.getUserInfoObject(userId)).thenReturn(user);
        BattleManager manager = new BattleManager();
        inject(manager, "userService", userService);
        return manager;
    }

    @SuppressWarnings("unchecked")
    private static void putBattle(BattleManager manager, long battleId, long playerId) {
        Battle battle = new Battle();
        battle.setBattleId(battleId);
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
