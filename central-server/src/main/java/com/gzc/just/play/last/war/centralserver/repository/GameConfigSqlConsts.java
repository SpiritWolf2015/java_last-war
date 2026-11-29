package com.gzc.just.play.last.war.centralserver.repository;

/** GameConfigSqlConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class GameConfigSqlConsts {

    /** 按配置键查询。 */
    public static final String SELECT_BY_KEY =
        "SELECT config_id, config_key, config_value, config_type, config_group "
            + "FROM game_configs WHERE config_key = ?";

    /** 插入一行并回填自增主键。 */
    public static final String INSERT_SQL =
        "INSERT INTO game_configs (config_key, config_value, config_type, config_group) VALUES (?, ?, ?, ?)";

    /** 按配置键删除。 */
    public static final String DELETE_BY_KEY = "DELETE FROM game_configs WHERE config_key = ?";

    private GameConfigSqlConsts() {
    }
}
