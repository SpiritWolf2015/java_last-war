package com.gzc.just.play.last.war.common.share.cache;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.NoRepositoryBean;

import java.io.Serializable;
import java.util.List;
import java.util.Optional;

/**
 * Cacheable data access interface
 * Provides caching support for all repositories
 */
@NoRepositoryBean
public interface CacheableRepository<T, ID extends Serializable> extends JpaRepository<T, ID> {
    
    /**
     * Find by ID (with cache)
     */
    Optional<T> findByIdCached(ID id);
    
    /**
     * Find all (with cache)
     */
    List<T> findAllCached();
    
    /**
     * Find by ID list (with cache)
     */
    List<T> findAllByIdCached(Iterable<ID> ids);
    
    /**
     * Save and update cache
     */
    <S extends T> S saveAndCache(S entity);
    
    /**
     * Batch save and update cache
     */
    <S extends T> List<S> saveAllAndCache(Iterable<S> entities);
    
    /**
     * Delete and evict cache
     */
    void deleteByIdAndEvictCache(ID id);
    
    /**
     * Delete entity and evict cache
     */
    void deleteAndEvictCache(T entity);
    
    /**
     * Batch delete and evict cache
     */
    void deleteAllAndEvictCache(Iterable<? extends T> entities);
    
    /**
     * Delete all and clear cache
     */
    void deleteAllAndEvictCache();
}