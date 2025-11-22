package com.gzc.just.play.last.war.common.share.cache;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Configuration;

/**
 * 缓存配置类
 * 启用Spring缓存机制，具体缓存操作由CacheManager组件提供
 */
@Configuration
@EnableCaching
public class CacheConfig {
    // Spring缓存配置由注解驱动，无需额外代码
}
