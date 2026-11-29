package com.gzc.just.play.last.war.centralserver.repository;

/** PlayerInventorySqlConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class PlayerInventorySqlConsts {

    /** 查询列清单。 */
    public static final String COLUMNS =
        "inventory_id, player_id, item_id, item_name, item_type, quantity, is_equipped, created_at";

    /** 按玩家查询全部行（WHERE 条件为语义关键）。 */
    public static final String SELECT_BY_PLAYER =
        "SELECT " + COLUMNS + " FROM player_inventory WHERE player_id = ?";

    /** 按玩家统计行数。 */
    public static final String COUNT_BY_PLAYER =
        "SELECT COUNT(*) FROM player_inventory WHERE player_id = ?";

    /** 插入一行并回填自增主键。 */
    public static final String INSERT_SQL =
        "INSERT INTO player_inventory (player_id, item_id, item_name, item_type, quantity, is_equipped, created_at) "
            + "VALUES (?, ?, ?, ?, ?, ?, ?)";

    private PlayerInventorySqlConsts() {
    }
}
