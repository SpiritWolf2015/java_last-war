package com.gzc.just.play.last.war.centralserver.battle;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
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
 * Async 态超时兜底（C++ 无此能力，属刻意补齐）：停留在「异步中」超过阈值的战斗被回滚并清理。
 */
@DisplayName("BattleManager：Async 态超时兜底")
class BattleManagerAsyncTimeoutTest {

    @Test
    @DisplayName("推进 Async 时写入进入时刻，推进 Play 时清空")
    void asyncTimestampLifecycle() {
        User user = user(101L);
        user.getBattleInfo().changeTypeWithState(BattleType.Match, BattleState.Wait);
        BattleManager manager = managerWith(user, 101L);
        putBattle(manager, 8001L, 101L);

        assertNull(battleOf(manager, 8001L).getAsyncSinceMillis());
        manager.markPlayersAsync(8001L);
        assertNotNull(battleOf(manager, 8001L).getAsyncSinceMillis(), "推进 Async 时应记录时刻");
        manager.markPlayersInBattle(8001L);
        assertNull(battleOf(manager, 8001L).getAsyncSinceMillis(), "进入 Play 后不再是异步态");
    }

    @Test
    @DisplayName("超过阈值的 Async 战斗被回滚并销毁")
    void expiredAsyncBattleIsRolledBackAndDestroyed() {
        User user = user(202L);
        user.getBattleInfo().changeTypeWithState(BattleType.Match, BattleState.Wait);
        BattleManager manager = managerWith(user, 202L);
        putBattle(manager, 8002L, 202L);
        manager.markPlayersAsync(8002L);
        battleOf(manager, 8002L).setAsyncSinceMillis(System.currentTimeMillis() - 60_000L);

        manager.rollbackExpiredAsyncBattles();

        assertFalse(manager.getBattleIds().contains(8002L), "超时战斗被移除");
        assertEquals(BattleType.Free, user.getBattleInfo().getBattleType());
        assertEquals(BattleState.Free, user.getBattleInfo().getBattleState());
    }

    @Test
    @DisplayName("未超过阈值的 Async 战斗不动")
    void notExpiredAsyncBattleIsKept() {
        User user = user(303L);
        user.getBattleInfo().changeTypeWithState(BattleType.Match, BattleState.Wait);
        BattleManager manager = managerWith(user, 303L);
        putBattle(manager, 8003L, 303L);
        manager.markPlayersAsync(8003L);

        manager.rollbackExpiredAsyncBattles();

        assertNotNull(battleOf(manager, 8003L), "未超时战斗保留");
        assertEquals(BattleState.Async, user.getBattleInfo().getBattleState());
    }

    @Test
    @DisplayName("不在异步态的战斗不受兜底影响")
    void nonAsyncBattleIsUntouched() {
        User user = user(404L);
        user.getBattleInfo().changeTypeWithState(BattleType.Match, BattleState.Wait);
        BattleManager manager = managerWith(user, 404L);
        putBattle(manager, 8004L, 404L);

        assertDoesNotThrow(() -> manager.rollbackExpiredAsyncBattles());
        assertNotNull(battleOf(manager, 8004L));
        assertEquals(BattleState.Wait, user.getBattleInfo().getBattleState());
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

    private static Battle battleOf(BattleManager manager, long battleId) {
        return manager.getBattle(battleId);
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
