package com.gzc.just.play.last.war.common.share.config;

import com.gzc.just.play.last.war.common.share.data.DataAccessService;
import com.gzc.just.play.last.war.common.share.data.impl.SQLiteDataAccessService;
import com.gzc.just.play.last.war.common.share.cache.UnifiedCacheService;
import com.gzc.just.play.last.war.common.share.cache.impl.CaffeineCacheService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;

/**
 * 数据访问配置类
 * 根据环境自动选择数据访问服务实现
 */
@Configuration
public class DataAccessConfig {
    
    private static final Logger logger = LoggerFactory.getLogger(DataAccessConfig.class);
    
    /**
     * 开发环境数据访问服务
     */
    @Bean
    @Profile("dev-all-in-one")
    @Primary
    public DataAccessService sqliteDataAccessService() {
        logger.info("初始化SQLite数据访问服务（开发环境）");
        return new SQLiteDataAccessService();
    }
    
    /**
     * 开发环境缓存服务
     */
    @Bean
    @Profile("dev-all-in-one")
    @Primary
    public UnifiedCacheService caffeineCacheService() {
        logger.info("初始化Caffeine缓存服务（开发环境）");
        return new CaffeineCacheService();
    }
    
    /**
     * 生产环境数据访问服务（需要实现MySQL版本）
     * 这里暂时返回null，需要后续实现MySQLDataAccessService
     */
    @Bean
    @Profile("prod")
    @Primary
    public DataAccessService mysqlDataAccessService() {
        logger.info("初始化MySQL数据访问服务（生产环境）");
        // TODO: 实现MySQLDataAccessService
        // return new MySQLDataAccessService();
        logger.warn("MySQL数据访问服务尚未实现，使用默认实现");
        return null;
    }
    
    /**
     * 生产环境缓存服务（需要实现Redis版本）
     * 这里暂时返回null，需要后续实现RedisCacheService
     */
    @Bean
    @Profile("prod")
    @Primary
    public UnifiedCacheService redisCacheService() {
        logger.info("初始化Redis缓存服务（生产环境）");
        // TODO: 实现RedisCacheService
        // return new RedisCacheService();
        logger.warn("Redis缓存服务尚未实现，使用默认实现");
        return null;
    }
}