package com.gzc.just.play.last.war.centralserver.achievement.repository;

import java.util.List;
import java.util.Optional;

import com.gzc.just.play.last.war.centralserver.achievement.PlayerAchievement;
import com.gzc.just.play.last.war.common.share.persistence.CrudRepository;

public interface PlayerAchievementRepository extends CrudRepository<PlayerAchievement, Long> {

    List<PlayerAchievement> findByPlayerId(long playerId);

    Optional<PlayerAchievement> findByPlayerIdAndAchievementId(long playerId, int achievementId);
}
