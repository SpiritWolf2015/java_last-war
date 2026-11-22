package com.gzc.just.play.last.war.allinone.config;

import javax.sql.DataSource;

import com.gzc.just.play.last.war.common.compat.JdbcTemplate;

/**
 * 数据源配置类
 * 提供 JdbcTemplate bean
 */
public class DataSourceConfig {

    /**
     * 创建 JdbcTemplate bean
     * JdbcStatusRepository 需要此 bean 来执行 JDBC 操作
     */
    public JdbcTemplate jdbcTemplate(DataSource dataSource) {
        return new JdbcTemplate(dataSource);
    }
}
