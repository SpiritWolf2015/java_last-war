package com.gzc.just.play.last.war.centralserver.inventory.repository;

import java.util.List;
import java.util.Optional;
import javax.inject.Inject;
import javax.sql.DataSource;

import com.gzc.just.play.last.war.centralserver.inventory.model.Item;
import com.gzc.just.play.last.war.centralserver.repository.AbstractJdbcRepository;
import com.gzc.just.play.last.war.common.compat.JdbcTemplate;
import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * ItemRepository 的原生 JDBC 实现：标准 CRUD 由 {@link AbstractJdbcRepository} 提供，
 * 本类只实现该接口声明的派生查询方法（原生 SQL，参数一律占位符绑定）。
 */
public class JdbcItemRepository extends AbstractJdbcRepository<Item, Long>
    implements ItemRepository, ProcessDao {

    /**
     * 构造仓储实现，运行期数据源由图注入。
     *
     * @param dataSource 运行期数据源
     */
    @Inject
    public JdbcItemRepository(DataSource dataSource) {
        super(new JdbcTemplate(dataSource), Item.class);
    }

    @Override
    public Optional<Item> findByName(String name) {
        return queryOne("SELECT * FROM `item` WHERE `name` = ?", name);
    }

    @Override
    public List<Item> findByType(String type) {
        return query("SELECT * FROM `item` WHERE `type` = ?", type);
    }

    @Override
    public List<Item> findStackableItems() {
        return query("SELECT * FROM `item` WHERE `stackable` = 1");
    }

    @Override
    public List<Item> findUsableItems() {
        return query("SELECT * FROM `item` WHERE `usable` = 1");
    }
}
