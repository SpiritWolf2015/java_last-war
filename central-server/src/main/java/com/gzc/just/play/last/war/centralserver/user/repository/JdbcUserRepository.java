package com.gzc.just.play.last.war.centralserver.user.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import com.gzc.just.play.last.war.centralserver.repository.AbstractJdbcRepository;
import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.centralserver.user.model.UserStatus;
import com.gzc.just.play.last.war.common.compat.JdbcTemplate;

/**
 * UserRepository 的原生 JDBC 实现：标准 CRUD 由 {@link AbstractJdbcRepository} 提供，
 * 本类只实现该接口声明的派生查询方法（原生 SQL，参数一律占位符绑定）。
 */
public class JdbcUserRepository extends AbstractJdbcRepository<User, Long>
    implements UserRepository {

    /**
     * 构造仓储实现。
     *
     * @param jdbcTemplate JDBC 模板
     */
    public JdbcUserRepository(JdbcTemplate jdbcTemplate) {
        super(jdbcTemplate, User.class);
    }

    @Override
    public Optional<User> findByUsername(String username) {
        return queryOne("SELECT * FROM `players` WHERE `username` = ?", username);
    }

    @Override
    public Optional<User> findByNickname(String nickname) {
        return queryOne("SELECT * FROM `players` WHERE `nickname` = ?", nickname);
    }

    @Override
    public List<User> findByGuildId(Long guildId) {
        return query("SELECT * FROM `players` WHERE `guild_id` = ?", guildId);
    }

    @Override
    public long countByStatus(UserStatus status) {
        Long value = queryScalar("SELECT COUNT(*) FROM `players` WHERE `status` = ?", Long.class, status.name());
                return value == null ? 0L : value;
    }

    @Override
    public List<User> findTopRankedUsers(int limit) {
        return query("SELECT * FROM `players` ORDER BY `rank_score` DESC LIMIT ?", limit);
    }

    @Override
    public List<User> findByIsVipTrue() {
        return query("SELECT * FROM `players` WHERE `is_vip` = 1");
    }

    @Override
    public List<User> findExpiredVipUsers(LocalDateTime now) {
        return query("SELECT * FROM `players` WHERE `is_vip` = 1 AND `vip_expire_time` < ?",
            now.toString());
    }

    @Override
    public List<User> findUsersNeedsPowerRecover(LocalDateTime before) {
        return query(
            "SELECT * FROM `players` WHERE `power` < `max_power` AND `last_power_recover_time` < ?",
            before.toString());
    }

    @Override
    public List<User> findByCreateTimeBetween(LocalDateTime startTime, LocalDateTime endTime) {
        return query("SELECT * FROM `players` WHERE `create_time` BETWEEN ? AND ?",
            startTime.toString(), endTime.toString());
    }

    @Override
    public List<User> findByLevelBetween(Integer minLevel, Integer maxLevel) {
        return query("SELECT * FROM `players` WHERE `level` BETWEEN ? AND ?", minLevel, maxLevel);
    }

    @Override
    public Optional<User> findStrongestUser() {
        return queryOne("SELECT * FROM `players` ORDER BY `battle_power` DESC LIMIT 1");
    }

    @Override
    public List<User> findTopPlayers(int limit) {
        return query("SELECT * FROM `players` ORDER BY `level` DESC, `experience` DESC LIMIT ?", limit);
    }
}
