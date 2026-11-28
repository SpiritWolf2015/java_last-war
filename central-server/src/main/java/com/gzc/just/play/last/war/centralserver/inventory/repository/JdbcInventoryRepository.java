package com.gzc.just.play.last.war.centralserver.inventory.repository;

import java.util.Optional;

import com.gzc.just.play.last.war.centralserver.inventory.model.Inventory;
import com.gzc.just.play.last.war.centralserver.repository.AbstractJdbcRepository;
import com.gzc.just.play.last.war.common.compat.JdbcTemplate;
import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * InventoryRepository 的原生 JDBC 实现：标准 CRUD 由 {@link AbstractJdbcRepository} 提供，
 * 本类只实现该接口声明的派生查询方法（原生 SQL，参数一律占位符绑定）。
 */
public class JdbcInventoryRepository extends AbstractJdbcRepository<Inventory, Long>
    implements InventoryRepository, ProcessDao {

    /**
     * 构造仓储实现。
     *
     * @param jdbcTemplate JDBC 模板
     */
    public JdbcInventoryRepository(JdbcTemplate jdbcTemplate) {
        super(jdbcTemplate, Inventory.class);
    }

    @Override
    public Optional<Inventory> findByPlayerId(Long playerId) {
        return queryOne("SELECT * FROM `inventory` WHERE `player_id` = ?", playerId);
    }
}
