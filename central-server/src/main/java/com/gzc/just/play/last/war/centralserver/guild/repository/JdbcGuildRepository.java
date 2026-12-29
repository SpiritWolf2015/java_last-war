package com.gzc.just.play.last.war.centralserver.guild.repository;

import java.util.Optional;
import javax.inject.Inject;
import javax.sql.DataSource;

import com.gzc.just.play.last.war.centralserver.guild.model.Guild;
import com.gzc.just.play.last.war.centralserver.repository.AbstractJdbcRepository;
import com.gzc.just.play.last.war.common.compat.JdbcTemplate;
import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * GuildRepository 的原生 JDBC 实现：标准 CRUD 由 {@link AbstractJdbcRepository} 提供，
 * 本类只实现该接口声明的派生查询方法（原生 SQL，参数一律占位符绑定）。
 */
public class JdbcGuildRepository extends AbstractJdbcRepository<Guild, Long>
    implements GuildRepository, ProcessDao {

    /**
     * 构造仓储实现，运行期数据源由图注入。
     *
     * @param dataSource 运行期数据源
     */
    @Inject
    public JdbcGuildRepository(DataSource dataSource) {
        super(new JdbcTemplate(dataSource), Guild.class);
    }

    @Override
    public Optional<Guild> findByName(String name) {
        return queryOne("SELECT * FROM `guild` WHERE `name` = ?", name);
    }
}
