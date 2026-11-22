package com.gzc.just.play.last.war.common.share.config;

import javax.sql.DataSource;

import com.gzc.just.play.last.war.common.share.cache.UnifiedCacheService;
import com.gzc.just.play.last.war.common.share.cache.impl.CaffeineCacheService;
import com.gzc.just.play.last.war.common.share.data.DataAccessService;
import com.gzc.just.play.last.war.common.share.data.impl.SQLiteDataAccessService;

/**
 * All-in-One开发模式自动配置
 * 仅在dev-all-in-one profile下生效
 */
public class DevAllInOneAutoConfiguration {

    /**
     * 配置SQLite数据访问服务
     */
    public DataAccessService sqliteDataAccessService() {
        return new SQLiteDataAccessService();
    }

    /**
     * 配置Caffeine缓存服务
     */
    public UnifiedCacheService caffeineCacheService() {
        return new CaffeineCacheService();
    }

    /**
     * 配置SQLite数据源
     */
    public DataSource sqliteDataSource() {
        return new SQLiteDataSourceConfig().dataSource();
    }

    /**
     * 配置开发环境特定的bean
     */
    public DevAllInOneProperties devAllInOneProperties() {
        return new DevAllInOneProperties();
    }

}
