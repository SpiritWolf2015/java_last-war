package com.gzc.just.play.last.war.common.share.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/**
 * All-in-One模式自动配置类
 * 根据类路径和配置条件自动装配相应的组件
 */
@Configuration
@Import({
    AllInOneConfig.class,
    DataAccessConfig.class,
    SQLiteDataSourceConfig.class,
    SQLiteAutoConfiguration.class,
    DevelopmentAutoConfiguration.class,
    ProductionAutoConfiguration.class
})
public class AutoConfiguration {

}
