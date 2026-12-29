package com.gzc.just.play.last.war.centralserver.hero;

import java.util.List;
import javax.inject.Inject;
import javax.sql.DataSource;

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
     * 构造仓储实现，运行期数据源由图注入。
     *
     * @param dataSource 运行期数据源
     */
    @Inject
    public JdbcUserHeroRepository(DataSource dataSource) {
        super(new JdbcTemplate(dataSource), UserHero.class);
    }

    @Override
    public List<UserHero> findByUserId(Long userId) {
        return query("SELECT * FROM `gameuser_hero` WHERE `user_id` = ?", userId);
    }
}
