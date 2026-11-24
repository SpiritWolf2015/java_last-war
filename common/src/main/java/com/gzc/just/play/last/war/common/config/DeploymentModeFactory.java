package com.gzc.just.play.last.war.common.config;

import java.util.Collections;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.common.share.cache.UnifiedCacheService;
import com.gzc.just.play.last.war.common.share.cache.impl.CaffeineCacheService;
import com.gzc.just.play.last.war.common.share.cache.impl.RedisCacheService;
import com.gzc.just.play.last.war.common.share.data.DataAccessService;
import com.gzc.just.play.last.war.common.share.data.impl.MySQLDataAccessService;
import com.gzc.just.play.last.war.common.share.data.impl.SQLiteDataAccessService;

/**
 * 部署形态显式工厂（ProcessService）：按形态构造对应的数据访问与缓存实现。
 *
 * <p>用 if/else 显式分支（SHALL NOT 用 switch(enum)，A10）；ALL_IN_ONE 构造
 * SQLite + Caffeine 完整实现，CLUSTER 构造 MySQL + Redis 完整实现，
 * SHALL NOT 返回 null 或静默降级（A4）。
 */
public class DeploymentModeFactory implements ProcessService {

    /** --mode= 启动参数前缀。 */
    private static final String MODE_PREFIX = "--mode=";

    /**
     * 从启动参数解析部署形态，无参数时默认 ALL_IN_ONE。
     *
     * @param args 启动参数
     * @return 显式解析出的部署形态
     */
    public DeploymentMode resolveMode(String[] args) {
        String modeText = null;
        if (args != null) {
            for (int i = 0; i < args.length; i++) {
                String arg = args[i];
                if (arg != null && arg.startsWith(MODE_PREFIX)) {
                    modeText = arg.substring(MODE_PREFIX.length());
                }
            }
        }
        if (modeText == null || modeText.isEmpty()) {
            return DeploymentMode.ALL_IN_ONE;
        }
        if ("ALL_IN_ONE".equals(modeText)) {
            return DeploymentMode.ALL_IN_ONE;
        }
        if ("CLUSTER".equals(modeText)) {
            return DeploymentMode.CLUSTER;
        }
        throw new IllegalArgumentException("Unsupported deployment mode: " + modeText);
    }

    /**
     * 按形态构造数据访问实现（默认配置快照）。
     *
     * @param mode 部署形态
     * @return 数据访问服务实例
     */
    public DataAccessService createDataAccess(DeploymentMode mode) {
        return createDataAccess(mode, new ServerConfig(Collections.emptyMap()));
    }

    /**
     * 按形态与启动配置快照构造数据访问实现。
     *
     * @param mode 部署形态
     * @param config 启动配置快照
     * @return 数据访问服务实例
     */
    public DataAccessService createDataAccess(DeploymentMode mode, ServerConfig config) {
        if (mode == DeploymentMode.ALL_IN_ONE) {
            return new SQLiteDataAccessService();
        }
        if (mode == DeploymentMode.CLUSTER) {
            return new MySQLDataAccessService(config);
        }
        throw new IllegalArgumentException("Unsupported deployment mode: " + mode);
    }

    /**
     * 按形态构造缓存实现（默认配置快照）。
     *
     * @param mode 部署形态
     * @return 缓存服务实例
     */
    public UnifiedCacheService createCache(DeploymentMode mode) {
        return createCache(mode, new ServerConfig(Collections.emptyMap()));
    }

    /**
     * 按形态与启动配置快照构造缓存实现。
     *
     * @param mode 部署形态
     * @param config 启动配置快照
     * @return 缓存服务实例
     */
    public UnifiedCacheService createCache(DeploymentMode mode, ServerConfig config) {
        if (mode == DeploymentMode.ALL_IN_ONE) {
            return new CaffeineCacheService();
        }
        if (mode == DeploymentMode.CLUSTER) {
            return new RedisCacheService(config);
        }
        throw new IllegalArgumentException("Unsupported deployment mode: " + mode);
    }
}
