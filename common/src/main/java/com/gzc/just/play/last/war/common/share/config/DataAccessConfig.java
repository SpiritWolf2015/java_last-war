package com.gzc.just.play.last.war.common.share.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.share.cache.UnifiedCacheService;
import com.gzc.just.play.last.war.common.share.cache.impl.CaffeineCacheService;
import com.gzc.just.play.last.war.common.share.cache.impl.RedisCacheService;
import com.gzc.just.play.last.war.common.share.data.DataAccessService;
import com.gzc.just.play.last.war.common.share.data.impl.MySQLDataAccessService;
import com.gzc.just.play.last.war.common.share.data.impl.SQLiteDataAccessService;

/**
 * 数据访问与缓存的显式工厂清单：ALL_IN_ONE 用 SQLite + Caffeine，CLUSTER 用 MySQL + Redis。
 *
 * <p>SHALL NOT 返回 null 占位或静默降级（A4）；构造期 SHALL NOT 连接中间件。
 */
public class DataAccessConfig {

    private static final Logger LOGGER = LoggerFactory.getLogger(DataAccessConfig.class);

    /** 构造 ALL_IN_ONE 形态的数据访问服务。 */
    public DataAccessService sqliteDataAccessService() {
        LOGGER.info("Initializing SQLite data access service (ALL_IN_ONE)");
        return new SQLiteDataAccessService();
    }

    /** 构造 ALL_IN_ONE 形态的缓存服务。 */
    public UnifiedCacheService caffeineCacheService() {
        LOGGER.info("Initializing Caffeine cache service (ALL_IN_ONE)");
        return new CaffeineCacheService();
    }

    /** 构造 CLUSTER 形态的数据访问服务（原生 JDBC）。 */
    public DataAccessService mysqlDataAccessService() {
        LOGGER.info("Initializing MySQL data access service (CLUSTER)");
        return new MySQLDataAccessService();
    }

    /** 构造 CLUSTER 形态的缓存服务（Jedis）。 */
    public UnifiedCacheService redisCacheService() {
        LOGGER.info("Initializing Redis cache service (CLUSTER)");
        return new RedisCacheService();
    }
}
