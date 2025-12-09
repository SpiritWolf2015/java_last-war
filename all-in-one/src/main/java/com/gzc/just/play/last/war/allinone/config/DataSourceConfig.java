package com.gzc.just.play.last.war.allinone.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;

/**
 * 数据源配置类
 * 为 all-in-one 和 dev-all-in-one 环境提供 JdbcTemplate bean
 */
@Configuration
@Profile({"all-in-one", "dev-all-in-one"})
public class DataSourceConfig {

    /**
     * 创建 JdbcTemplate bean
     * JdbcStatusRepository 需要此 bean 来执行 JDBC 操作
     */
    @Bean
    @ConditionalOnBean(DataSource.class)
    public JdbcTemplate jdbcTemplate(DataSource dataSource) {
        return new JdbcTemplate(dataSource);
    }
}
