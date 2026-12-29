package com.gzc.just.play.last.war.centralserver.repository;

import java.util.Optional;
import javax.inject.Inject;
import javax.sql.DataSource;

import com.gzc.just.play.last.war.centralserver.model.Player;
import com.gzc.just.play.last.war.common.compat.JdbcTemplate;
import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * CentralPlayerRepository 的原生 JDBC 实现：标准 CRUD 由 {@link AbstractJdbcRepository} 提供，
 * 本类只实现该接口声明的派生查询方法（原生 SQL，参数一律占位符绑定）。
 */
public class JdbcCentralPlayerRepository extends AbstractJdbcRepository<Player, Long>
    implements CentralPlayerRepository, ProcessDao {

    /**
     * 构造仓储实现，运行期数据源由图注入。
     *
     * @param dataSource 运行期数据源
     */
    @Inject
    public JdbcCentralPlayerRepository(DataSource dataSource) {
        super(new JdbcTemplate(dataSource), Player.class);
    }

    @Override
    public Optional<Player> findByUsername(String username) {
        return queryOne("SELECT * FROM `players` WHERE `username` = ?", username);
    }

    @Override
    public Optional<Player> findByEmail(String email) {
        return queryOne("SELECT * FROM `players` WHERE `email` = ?", email);
    }

    @Override
    public boolean existsByUsername(String username) {
        Integer value = queryScalar("SELECT COUNT(*) FROM `players` WHERE `username` = ?", Integer.class, username);
                return value != null && value > 0;
    }

    @Override
    public boolean existsByEmail(String email) {
        Integer value = queryScalar("SELECT COUNT(*) FROM `players` WHERE `email` = ?", Integer.class, email);
                return value != null && value > 0;
    }

    @Override
    public Optional<Player> findByUsernameAndPassword(String username, String password) {
        return queryOne("SELECT * FROM `players` WHERE `username` = ? AND `password` = ?", username, password);
    }
}
