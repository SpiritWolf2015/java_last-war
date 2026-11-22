package com.gzc.just.play.last.war.centralserver.repository;

import lombok.Getter;
import lombok.Setter;

import com.gzc.just.play.last.war.common.layer.process.ProcessPojo;

/**
 * player_inventory 表的行数据载体（原生 JDBC 映射用）。
 *
 * <p>贫血化 POJO：只持有列值，SQL 与 ResultSet 映射逻辑由 PlayerInventoryJdbcRepository 承担。
 */
@Getter
@Setter
public class PlayerInventoryRow implements ProcessPojo {

    /** 主键 inventory_id。 */
    private long inventoryId;

    /** 所属玩家 player_id。 */
    private long playerId;

    /** 物品 ID item_id。 */
    private long itemId;

    /** 物品名称 item_name。 */
    private String itemName;

    /** 物品类型 item_type。 */
    private int itemType;

    /** 数量 quantity。 */
    private int quantity;

    /** 是否装备 is_equipped。 */
    private int isEquipped;

    /** 创建时间 created_at。 */
    private String createdAt;
}
