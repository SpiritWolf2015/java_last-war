package com.gzc.just.play.last.war.common.share.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 生产环境自动配置。 */
@Configuration
@ConditionalOnProperty(name = "spring.profiles.active", havingValue = "prod")
public class ProductionAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public ProductionConfig productionConfig() {
        return new ProductionConfig();
    }
}
