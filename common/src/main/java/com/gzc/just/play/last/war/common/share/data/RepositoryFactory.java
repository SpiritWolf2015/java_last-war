package com.gzc.just.play.last.war.common.share.data;

import java.io.Serializable;

import org.springframework.data.jpa.repository.JpaRepository;

import com.gzc.just.play.last.war.common.share.cache.UnifiedCacheService;

/**
 * 统一Repository工厂接口
 * 用于创建支持不同数据库的Repository实例
 */
public interface RepositoryFactory {

    /**
     * 创建Repository实例
     */
    <T, I extends Serializable> JpaRepository<T, I> createRepository(Class<T> entityClass);

    /**
     * 创建带缓存的Repository实例
     */
    <T, I extends Serializable> CachedRepository<T, I> createCachedRepository(Class<T> entityClass);

    /**
     * 获取数据访问服务
     */
    DataAccessService getDataAccessService();

    /**
     * 获取缓存服务
     */
    UnifiedCacheService getCacheService();

}
