package com.gzc.just.play.last.war.centralserver.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.centralserver.achievement.AchievementManager;
import com.gzc.just.play.last.war.centralserver.achievement.PlayerAchievement;
import com.gzc.just.play.last.war.centralserver.achievement.repository.PlayerAchievementRepository;

@ExtendWith(MockitoExtension.class)
@DisplayName("BattleAchievementFacade：成就持久化")
class BattleAchievementFacadePersistenceTest {

    @Mock
    private PlayerAchievementRepository playerAchievementRepository;

    @Test
    @DisplayName("onBattleSettled：应把默认战斗成就进度同步写入仓储")
    void onBattleSettledShouldPersistAchievementProgress() {
        BattleAchievementFacade facade = new BattleAchievementFacade(new AchievementManager());
        setField(facade, "playerAchievementRepository", playerAchievementRepository);
        facade.init();

        when(playerAchievementRepository.findByPlayerId(1001L)).thenReturn(List.of());
        when(playerAchievementRepository.findByPlayerIdAndAchievementId(anyLong(), anyInt()))
            .thenReturn(Optional.empty());
        when(playerAchievementRepository.save(any(PlayerAchievement.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        facade.onBattleSettled(1001L, true, 12);

        ArgumentCaptor<PlayerAchievement> captor = ArgumentCaptor.forClass(PlayerAchievement.class);
        verify(playerAchievementRepository, times(3)).save(captor.capture());

        List<PlayerAchievement> saved = captor.getAllValues();
        assertEquals(3, saved.size());
        assertTrue(saved.stream().anyMatch(
            item -> item.getAchievementId() == CentralBattleConsts.FIRST_VICTORY_ID && item.isCompleted()));
        assertTrue(saved.stream().anyMatch(item -> item.getAchievementId() == CentralBattleConsts.TOTAL_VICTORY_ID
            && item.getCurrentProgress() == 1));
        assertTrue(saved.stream().anyMatch(item -> item.getAchievementId() == CentralBattleConsts.TOTAL_KILLS_ID
            && item.getCurrentProgress() == 12));
    }

    private static void setField(Object target, String fieldName, Object value) {
        try {
            Field field = target.getClass().getDeclaredField(fieldName);
            field.setAccessible(true);
            field.set(target, value);
        } catch (Exception e) {
            throw new RuntimeException("Failed to set field: " + fieldName, e);
        }
    }
}
