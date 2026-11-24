package com.gzc.just.play.last.war.centralserver.achievement.repository;

import java.util.List;
import java.util.Optional;

import com.gzc.just.play.last.war.centralserver.achievement.PlayerAchievement;
import com.gzc.just.play.last.war.centralserver.repository.AbstractJdbcRepository;
import com.gzc.just.play.last.war.common.compat.JdbcTemplate;

/**
 * PlayerAchievementRepository 的原生 JDBC 实现：标准 CRUD 由 {@link AbstractJdbcRepository} 提供，
 * 本类只实现该接口声明的派生查询方法（原生 SQL，参数一律占位符绑定）。
 */
public class JdbcPlayerAchievementRepository extends AbstractJdbcRepository<PlayerAchievement, Long>
    implements PlayerAchievementRepository {

    /**
     * 构造仓储实现。
     *
     * @param jdbcTemplate JDBC 模板
     */
    public JdbcPlayerAchievementRepository(JdbcTemplate jdbcTemplate) {
        super(jdbcTemplate, PlayerAchievement.class);
    }

    @Override
    public List<PlayerAchievement> findByPlayerId(long playerId) {
        return query("SELECT * FROM `player_achievements` WHERE `player_id` = ?", playerId);
    }

    @Override
    public Optional<PlayerAchievement> findByPlayerIdAndAchievementId(long playerId, int achievementId) {
        return queryOne(
            "SELECT * FROM `player_achievements` WHERE `player_id` = ? AND `achievement_id` = ?",
            playerId, achievementId);
    }
}
