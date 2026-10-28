package com.gzc.just.play.last.war.common.share.cache;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.NoRepositoryBean;

import java.io.Serializable;
import java.util.List;
import java.util.Optional;

/**
 * 可缓存的数据访问接口
 * 为所有 Repository 提供缓存支持
 */
@NoRepositoryBean
public interface CacheableRepository<T, ID extends Serializable> extends JpaRepository<T, ID> {
    
    /**
     * 按 ID 查询（带缓存）
     */
    Optional<T> findByIdCached(ID id);
    
    /**
     * 查询全部（带缓存）
     */
    List<T> findAllCached();
    
    /**
     * 按 ID 列表查询（带缓存）
     */
    List<T> findAllByIdCached(Iterable<ID> ids);
    
    /**
     * 保存并更新缓存
     */
    <S extends T> S saveAndCache(S entity);
    
    /**
     * 批量保存并更新缓存
     */
    <S extends T> List<S> saveAllAndCache(Iterable<S> entities);
    
    /**
     * 删除并失效缓存
     */
    void deleteByIdAndEvictCache(ID id);
    
    /**
     * 删除实体并失效缓存
     */
    void deleteAndEvictCache(T entity);
    
    /**
     * 批量删除并失效缓存
     */
    void deleteAllAndEvictCache(Iterable<? extends T> entities);
    
    /**
     * 删除全部并清空缓存
     */
    void deleteAllAndEvictCache();
}