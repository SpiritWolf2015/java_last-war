package com.gzc.just.play.last.war.centralserver.repository;

import lombok.Getter;
import lombok.Setter;

import com.gzc.just.play.last.war.common.layer.process.ProcessPojo;

/**
 * game_configs 表的行数据载体（原生 JDBC 映射用）。
 *
 * <p>贫血化 POJO：只持有列值，SQL 与 ResultSet 映射逻辑由 GameConfigJdbcRepository 承担。
 */
@Getter
@Setter
public class GameConfigRow implements ProcessPojo {

    /** 主键 config_id。 */
    private long configId;

    /** 配置键 config_key（唯一）。 */
    private String configKey;

    /** 配置值 config_value。 */
    private String configValue;

    /** 配置类型 config_type。 */
    private String configType;

    /** 配置分组 config_group。 */
    private String configGroup;
}
