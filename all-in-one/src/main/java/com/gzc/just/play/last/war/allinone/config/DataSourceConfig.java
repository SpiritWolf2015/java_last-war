package com.gzc.just.play.last.war.allinone.config;

import javax.sql.DataSource;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 数据源配置类
 * 提供 JdbcTemplate bean
 */
@Configuration
public class DataSourceConfig {

    /**
     * 创建 JdbcTemplate bean
     * JdbcStatusRepository 需要此 bean 来执行 JDBC 操作
     */
    @Bean
    @ConditionalOnMissingBean(JdbcTemplate.class)
    public JdbcTemplate jdbcTemplate(DataSource dataSource) {
        return new JdbcTemplate(dataSource);
    }
}
