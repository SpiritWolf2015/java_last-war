package com.gzc.just.play.last.war.common.share.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** 开发环境自动配置。 */
@Configuration
@ConditionalOnProperty(name = "all-in-one.enabled", havingValue = "true", matchIfMissing = true)
public class DevelopmentAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public DevelopmentConfig developmentConfig() {
        return new DevelopmentConfig();
    }
}
