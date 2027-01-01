package com.gzc.just.play.last.war.common.config;

import java.util.Collection;
import java.util.Collections;
import javax.inject.Inject;
import javax.inject.Singleton;

import picocli.CommandLine;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.common.registry.ExplicitHandlerCollection;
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
@Singleton
public class DeploymentModeFactory implements ProcessService {

    /** 进程级配置值对象构造入口，由编译期图注入。 */
    private final ProcessConfigFactoryDao processConfigFactoryDao;

    /** 由图构造的默认实例。 */
    @Inject
    public DeploymentModeFactory(ProcessConfigFactoryDao processConfigFactoryDao) {
        this.processConfigFactoryDao = processConfigFactoryDao;
    }

    /**
     * 从启动参数解析部署形态，无参数时默认 ALL_IN_ONE。
     *
     * <p>参数由 {@link StartupArgs} 声明、Picocli 解析；形态合法性仍用 if/else 显式校验
     * （SHALL NOT 用 switch(enum)，A10），非法值 SHALL 显式失败、SHALL NOT 静默降级（A4）。
     *
     * @param args 启动参数
     * @return 显式解析出的部署形态
     */
    public DeploymentMode resolveMode(String[] args) {
        StartupArgs startupArgs = processConfigFactoryDao.startupArgs();
        CommandLine commandLine = new CommandLine(startupArgs);
        String[] safeArgs = args == null ? new String[0] : args;
        try {
            commandLine.parseArgs(safeArgs);
        } catch (CommandLine.ParameterException e) {
            throw new IllegalArgumentException("Invalid startup arguments: " + e.getMessage(), e);
        }
        String modeText = startupArgs.getMode();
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
        return createDataAccess(mode, processConfigFactoryDao.serverConfig(Collections.emptyMap()));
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
        return createCache(mode, processConfigFactoryDao.serverConfig(Collections.emptyMap()));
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

    /** 构造启动参数值对象（dao 具名入口的 service 层委托）。 */
    public StartupArgs startupArgs() {
        return processConfigFactoryDao.startupArgs();
    }

    /** 构造显式处理器集合值对象（dao 具名入口的 service 层委托）。 */
    public ExplicitHandlerCollection explicitHandlerCollection(Collection<SimpleMessageHandler> handlers) {
        return processConfigFactoryDao.explicitHandlerCollection(handlers);
    }
}
