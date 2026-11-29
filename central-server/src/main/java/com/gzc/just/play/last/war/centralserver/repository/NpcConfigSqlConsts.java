package com.gzc.just.play.last.war.centralserver.repository;

/** NpcConfigSqlConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class NpcConfigSqlConsts {

    /** 查询列清单。 */
    public static final String COLUMNS =
        "npc_id, npc_name, npc_type, level, health, attack, defense, behavior_type, ai_config";

    /** 按主键查询。 */
    public static final String SELECT_BY_ID =
        "SELECT " + COLUMNS + " FROM npc_configs WHERE npc_id = ?";

    /** 按 NPC 类型查询多行。 */
    public static final String SELECT_BY_TYPE =
        "SELECT " + COLUMNS + " FROM npc_configs WHERE npc_type = ?";

    /** 插入一行并回填自增主键。 */
    public static final String INSERT_SQL =
        "INSERT INTO npc_configs (npc_name, npc_type, level, health, attack, defense, behavior_type, ai_config) "
            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";

    private NpcConfigSqlConsts() {
    }
}
