package com.gzc.just.play.last.war.centralserver.inventory.repository;

import java.util.List;
import javax.inject.Inject;
import javax.sql.DataSource;

import com.gzc.just.play.last.war.centralserver.inventory.model.ItemStack;
import com.gzc.just.play.last.war.centralserver.repository.AbstractJdbcRepository;
import com.gzc.just.play.last.war.common.compat.JdbcTemplate;
import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * ItemStackRepository 的原生 JDBC 实现：标准 CRUD 由 {@link AbstractJdbcRepository} 提供，
 * 本类只实现该接口声明的派生查询方法（原生 SQL，参数一律占位符绑定）。
 */
public class JdbcItemStackRepository extends AbstractJdbcRepository<ItemStack, Long>
    implements ItemStackRepository, ProcessDao {

    /**
     * 构造仓储实现，运行期数据源由图注入。
     *
     * @param dataSource 运行期数据源
     */
    @Inject
    public JdbcItemStackRepository(DataSource dataSource) {
        super(new JdbcTemplate(dataSource), ItemStack.class);
    }

    @Override
    public List<ItemStack> findByInventoryId(Long inventoryId) {
        return query("SELECT * FROM `item_stack` WHERE `inventory_id` = ?", inventoryId);
    }

    @Override
    public List<ItemStack> findByInventoryIdAndItemId(Long inventoryId, Long itemId) {
        return query("SELECT * FROM `item_stack` WHERE `inventory_id` = ? AND `item_id` = ?", inventoryId, itemId);
    }

    @Override
    public Integer sumQuantitiesByInventoryId(Long inventoryId) {
        return queryScalar(
            "SELECT COALESCE(SUM(`quantity`), 0) FROM `item_stack` WHERE `inventory_id` = ?",
            Integer.class, inventoryId);
    }

    @Override
    public Integer sumQuantitiesByInventoryIdAndItemId(Long inventoryId, Long itemId) {
        return queryScalar(
            "SELECT COALESCE(SUM(`quantity`), 0) FROM `item_stack` WHERE `inventory_id` = ? AND `item_id` = ?",
            Integer.class, inventoryId, itemId);
    }
}
