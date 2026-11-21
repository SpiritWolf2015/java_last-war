package com.gzc.just.play.last.war.centralserver.quest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.gzc.just.play.last.war.centralserver.battle.BattleQuestTypes;
import com.gzc.just.play.last.war.centralserver.cache.StatusCache;
import com.gzc.just.play.last.war.centralserver.quest.model.Quest;
import com.gzc.just.play.last.war.centralserver.quest.model.QuestProgress;
import com.gzc.just.play.last.war.centralserver.quest.model.Status;
import com.gzc.just.play.last.war.centralserver.quest.repository.QuestProgressRepository;
import com.gzc.just.play.last.war.centralserver.quest.repository.QuestRepository;
import com.gzc.just.play.last.war.centralserver.repository.StatusRepository;
import com.gzc.just.play.last.war.centralserver.user.model.User;

@ExtendWith(MockitoExtension.class)
@DisplayName("QuestManager：任务统一与奖励发放")
class QuestManagerTest {

    @Mock
    private QuestRepository questRepository;

    @Mock
    private QuestProgressRepository questProgressRepository;

    @Mock
    private StatusRepository statusRepository;

    @Mock
    private StatusCache statusCache;

    @Test
    @DisplayName("updateQuestProgress：达成目标后应自动完成任务并把奖励写回 User")
    void updateQuestProgressShouldAutoCompleteAndGrantRewardsToUser() {
        QuestManager questManager =
            new QuestManager(questRepository, questProgressRepository, statusRepository, statusCache);

        Long playerId = 1001L;
        Long questId = 2001L;

        Quest quest = new Quest("参与首战", "完成 1 场战斗", BattleQuestTypes.GAME_PLAY, 1, 1, 100, 5, 50);
        quest.setId(questId);

        QuestProgress progress = new QuestProgress();
        progress.setPlayerId(playerId);
        progress.setQuestId(questId);
        progress.setStatus(Status.ACCEPTED);
        progress.setProgress(0);
        progress.setAcceptTime(System.currentTimeMillis());

        User user = new User();
        user.setUserId(playerId);
        user.setLevel(1);
        user.setGold(10L);
        user.setGems(2L);
        user.setExp(0L);

        when(questProgressRepository.findByPlayerId(playerId)).thenReturn(List.of(progress));
        when(questRepository.findById(questId)).thenReturn(Optional.of(quest));
        when(questRepository.findAll()).thenReturn(List.of(quest));
        when(statusRepository.findById(playerId)).thenReturn(Optional.of(user));
        when(statusRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(questProgressRepository.save(any(QuestProgress.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        questManager.updateQuestProgress(playerId, BattleQuestTypes.GAME_PLAY, 1);

        assertEquals(Status.COMPLETED, progress.getStatus());
        assertEquals(1, progress.getProgress());
        assertEquals(110L, user.getGold());
        assertEquals(7L, user.getGems());
        assertEquals(50L, user.getExp());

        verify(questProgressRepository, atLeastOnce()).save(progress);
        verify(statusRepository).save(user);
        verify(statusCache).put(user);
    }
}
