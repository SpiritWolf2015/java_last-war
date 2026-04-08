package com.gzc.just.play.last.war.centralserver.achievement.repository;

import com.gzc.just.play.last.war.centralserver.achievement.PlayerAchievement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PlayerAchievementRepository extends JpaRepository<PlayerAchievement, Long> {

    List<PlayerAchievement> findByPlayerId(long playerId);

    Optional<PlayerAchievement> findByPlayerIdAndAchievementId(long playerId, int achievementId);
}
