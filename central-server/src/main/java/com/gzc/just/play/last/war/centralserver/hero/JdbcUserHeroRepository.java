package com.gzc.just.play.last.war.centralserver.hero;

import java.util.List;

import com.gzc.just.play.last.war.centralserver.repository.AbstractJdbcRepository;
import com.gzc.just.play.last.war.common.compat.JdbcTemplate;
import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * UserHeroRepository 的原生 JDBC 实现：标准 CRUD 由 {@link AbstractJdbcRepository} 提供，
 * 本类只实现该接口声明的派生查询方法（原生 SQL，参数一律占位符绑定）。
 */
public class JdbcUserHeroRepository extends AbstractJdbcRepository<UserHero, Long>
    implements UserHeroRepository, ProcessDao {

    /**
     * 构造仓储实现。
     *
     * @param jdbcTemplate JDBC 模板
     */
    public JdbcUserHeroRepository(JdbcTemplate jdbcTemplate) {
        super(jdbcTemplate, UserHero.class);
    }

    @Override
    public List<UserHero> findByUserId(Long userId) {
        return query("SELECT * FROM `gameuser_hero` WHERE `user_id` = ?", userId);
    }
}
