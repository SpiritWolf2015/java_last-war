package com.gzc.just.play.last.war.common.share.cache;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.jpa.repository.support.JpaEntityInformation;
import org.springframework.data.jpa.repository.support.SimpleJpaRepository;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import java.io.Serializable;
import java.util.List;
import java.util.Optional;

/**
 * Cacheable repository data access implementation class
 */
public class CacheableRepositoryImpl<T, ID extends Serializable> extends SimpleJpaRepository<T, ID> implements CacheableRepository<T, ID> {

    private static final Logger log = LoggerFactory.getLogger(CacheableRepositoryImpl.class);

    private final EntityManager entityManager;
    private final CacheManager cacheManager;
    private final JpaEntityInformation<T, ?> entityInformation;
    
    /**
     * Constructor
     */
    public CacheableRepositoryImpl(JpaEntityInformation<T, ?> entityInformation, EntityManager entityManager, CacheManager cacheManager) {
        super(entityInformation.getJavaType(), entityManager);
        this.entityManager = entityManager;
        this.entityInformation = entityInformation;
        this.cacheManager = cacheManager;
    }
    
    /**
     * Find by ID and cache
     */
    @Override
    @Transactional(readOnly = true)
    public Optional<T> findByIdCached(ID id) {
        try {
            String cacheKey = buildCacheKey(id);
            
            // First check cache
            T cachedValue = cacheManager.get(cacheKey, entityInformation.getJavaType());
            if (cachedValue != null) {
                return Optional.of(cachedValue);
            }
            
            // Cache miss, fetch from database
            Optional<T> result = findById(id);
            
            if (result.isPresent()) {
                // Cache the result
                cacheManager.set(cacheKey, result.get());
            }
            
            return result;
        } catch (Exception e) {
            log.error("Error finding by ID with caching", e);
            return Optional.empty();
        }
    }
    
    /**
     * Find all and cache
     */
    @Override
    @Transactional(readOnly = true)
    public List<T> findAllCached() {
        try {
            String cacheKey = buildCacheKey("all");
            
            // First check cache
            List<T> cachedValue = cacheManager.get(cacheKey, List.class);
            if (cachedValue != null) {
                return cachedValue;
            }
            
            // Cache miss, fetch from database
            List<T> result = findAll();
            
            // Cache the result
            cacheManager.set(cacheKey, result);
            
            return result;
        } catch (Exception e) {
            log.error("Error finding all with caching", e);
            return List.of();
        }
    }
    
    /**
     * Find by ID list and cache
     */
    @Override
    @Transactional(readOnly = true)
    public List<T> findAllByIdCached(Iterable<ID> ids) {
        try {
            String cacheKey = buildCacheKey("ids_" + ids.toString());
            
            // First check cache
            List<T> cachedValue = cacheManager.get(cacheKey, List.class);
            if (cachedValue != null) {
                return cachedValue;
            }
            
            // Cache miss, fetch from database
            List<T> result = findAllById(ids);
            
            // Cache the result
            cacheManager.set(cacheKey, result);
            
            return result;
        } catch (Exception e) {
            log.error("Error finding all by IDs with caching", e);
            return List.of();
        }
    }
    
    /**
     * Save and update cache
     */
    @Override
    @Transactional
    public <S extends T> S saveAndCache(S entity) {
        try {
            // Save to database
            S savedEntity = save(entity);
            
            // Update cache
            String cacheKey = buildCacheKey(entityInformation.getId(savedEntity));
            cacheManager.set(cacheKey, savedEntity);
            
            // Also invalidate "all" cache
            cacheManager.delete(buildCacheKey("all"));
            
            return savedEntity;
        } catch (Exception e) {
            log.error("Error saving with caching", e);
            throw e;
        }
    }
    
    /**
     * Batch save and update cache
     */
    @Override
    @Transactional
    public <S extends T> List<S> saveAllAndCache(Iterable<S> entities) {
        try {
            // Save to database
            List<S> savedEntities = saveAll(entities);
            
            // Update cache for each entity
            for (S entity : savedEntities) {
                String cacheKey = buildCacheKey(entityInformation.getId(entity));
                cacheManager.set(cacheKey, entity);
            }
            
            // Invalidate "all" cache
            cacheManager.delete(buildCacheKey("all"));
            
            return savedEntities;
        } catch (Exception e) {
            log.error("Error saving all with caching", e);
            throw e;
        }
    }
    
    /**
     * Delete and evict cache
     */
    @Override
    @Transactional
    public void deleteByIdAndEvictCache(ID id) {
        try {
            // Delete from database
            deleteById(id);
            
            // Evict from cache
            cacheManager.delete(buildCacheKey(id));
            
            // Also invalidate "all" cache
            cacheManager.delete(buildCacheKey("all"));
        } catch (Exception e) {
            log.error("Error deleting by ID with cache eviction", e);
            throw e;
        }
    }
    
    /**
     * Delete entity and evict cache
     */
    @Override
    @Transactional
    public void deleteAndEvictCache(T entity) {
        try {
            // Get ID before deletion
            ID id = (ID) entityInformation.getId(entity);
            
            // Delete from database
            delete(entity);
            
            // Evict from cache
            cacheManager.delete(buildCacheKey(id));
            
            // Also invalidate "all" cache
            cacheManager.delete(buildCacheKey("all"));
        } catch (Exception e) {
            log.error("Error deleting with cache eviction", e);
            throw e;
        }
    }
    
    /**
     * Batch delete and evict cache
     */
    @Override
    @Transactional
    public void deleteAllAndEvictCache(Iterable<? extends T> entities) {
        try {
            // Delete from database
            deleteAll(entities);
            
            // Evict from cache for each entity
            for (T entity : entities) {
                ID id = (ID) entityInformation.getId(entity);
                if (id != null) {
                    cacheManager.delete(buildCacheKey(id));
                }
            }
            
            // Also invalidate "all" cache
            cacheManager.delete(buildCacheKey("all"));
        } catch (Exception e) {
            log.error("Error deleting all with cache eviction", e);
            throw e;
        }
    }
    
    /**
     * Delete all and clear cache
     */
    @Override
    @Transactional
    public void deleteAllAndEvictCache() {
        try {
            // Delete from database
            deleteAll();
            
            // Clear all cache
            cacheManager.clear();
        } catch (Exception e) {
            log.error("Error deleting all with cache clearing", e);
            throw e;
        }
    }
    
    /**
     * Build cache key
     */
    private String buildCacheKey(Object id) {
        String className = entityInformation.getJavaType().getSimpleName();
        return className + ":" + id;
    }
}