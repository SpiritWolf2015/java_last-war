package com.gzc.just.play.last.war.centralserver.quest.repository;

import java.util.List;
import java.util.Optional;

import com.gzc.just.play.last.war.centralserver.quest.model.QuestProgress;
import com.gzc.just.play.last.war.centralserver.quest.model.Status;
import com.gzc.just.play.last.war.common.share.persistence.CrudRepository;

public interface QuestProgressRepository extends CrudRepository<QuestProgress, Long> {

    List<QuestProgress> findByPlayerId(Long playerId);

    Optional<QuestProgress> findByPlayerIdAndQuestId(Long playerId, Long questId);

    List<QuestProgress> findByPlayerIdAndStatus(Long playerId, Status status);

    List<QuestProgress> findByQuestId(Long questId);

    void updateProgress( Long playerId,  Long questId,
         Integer progress);

    void updateStatus( Long playerId,  Long questId,
         Status status);

    void deleteByPlayerId( Long playerId);

    Long countCompletedQuestsByPlayerId( Long playerId);
}
