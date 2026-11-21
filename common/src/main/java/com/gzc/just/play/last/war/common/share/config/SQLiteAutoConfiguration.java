package com.gzc.just.play.last.war.common.share.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** SQLite 数据源自动配置。 */
@Configuration
@ConditionalOnClass(name = "org.sqlite.JDBC")
@ConditionalOnProperty(name = "spring.profiles.active", havingValue = "dev-all-in-one")
public class SQLiteAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public SQLiteDataSourceConfig sqliteDataSourceConfig() {
        return new SQLiteDataSourceConfig();
    }
}
