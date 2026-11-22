package com.gzc.just.play.last.war.common.config;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.common.share.cache.UnifiedCacheService;
import com.gzc.just.play.last.war.common.share.cache.impl.CaffeineCacheService;
import com.gzc.just.play.last.war.common.share.data.DataAccessService;
import com.gzc.just.play.last.war.common.share.data.impl.SQLiteDataAccessService;

/**
 * 部署形态显式工厂（ProcessService）：按形态构造对应的数据访问与缓存实现。
 *
 * <p>用 if/else 显式分支（SHALL NOT 用 switch(enum)，A10）；ALL_IN_ONE 构造
 * SQLite + Caffeine 完整实现，CLUSTER 显式抛出 UnsupportedOperationException
 * （集群实现登记后续 change），SHALL NOT 返回 null 或静默降级到 SQLite（A4）。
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
     * 按形态构造数据访问实现。
     *
     * @param mode 部署形态
     * @return 数据访问服务实例
     */
    public DataAccessService createDataAccess(DeploymentMode mode) {
        if (mode == DeploymentMode.ALL_IN_ONE) {
            return new SQLiteDataAccessService();
        }
        throw unsupportedClusterMode();
    }

    /**
     * 按形态构造缓存实现。
     *
     * @param mode 部署形态
     * @return 缓存服务实例
     */
    public UnifiedCacheService createCache(DeploymentMode mode) {
        if (mode == DeploymentMode.ALL_IN_ONE) {
            return new CaffeineCacheService();
        }
        throw unsupportedClusterMode();
    }

    /** 集群形态未实现时的显式失败说明。 */
    private UnsupportedOperationException unsupportedClusterMode() {
        return new UnsupportedOperationException(
            "CLUSTER deployment mode (MySQL + Redis) is not implemented yet; "
                + "it is registered as a follow-up change. Only ALL_IN_ONE is runnable.");
    }
}
