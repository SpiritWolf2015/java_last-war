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
 * 可缓存 Repository 的数据访问实现类
 */
public class CacheableRepositoryImpl<T, ID extends Serializable> extends SimpleJpaRepository<T, ID> implements CacheableRepository<T, ID> {

    private static final Logger log = LoggerFactory.getLogger(CacheableRepositoryImpl.class);

    private final EntityManager entityManager;
    private final CacheManager cacheManager;
    private final JpaEntityInformation<T, ?> entityInformation;
    
    /**
     * 构造方法
     */
    public CacheableRepositoryImpl(JpaEntityInformation<T, ?> entityInformation, EntityManager entityManager, CacheManager cacheManager) {
        super(entityInformation.getJavaType(), entityManager);
        this.entityManager = entityManager;
        this.entityInformation = entityInformation;
        this.cacheManager = cacheManager;
    }
    
    /**
     * 按 ID 查询并缓存
     */
    @Override
    @Transactional(readOnly = true)
    public Optional<T> findByIdCached(ID id) {
        try {
            String cacheKey = buildCacheKey(id);
            
            // 先查缓存
            T cachedValue = cacheManager.get(cacheKey, entityInformation.getJavaType());
            if (cachedValue != null) {
                return Optional.of(cachedValue);
            }
            
            // 缓存未命中，回源数据库
            Optional<T> result = findById(id);
            
            if (result.isPresent()) {
                // 把结果写入缓存
                cacheManager.set(cacheKey, result.get());
            }
            
            return result;
        } catch (Exception e) {
            log.error("Error finding by ID with caching", e);
            return Optional.empty();
        }
    }
    
    /**
     * 查询全部并缓存
     */
    @Override
    @Transactional(readOnly = true)
    public List<T> findAllCached() {
        try {
            String cacheKey = buildCacheKey("all");
            
            // 先查缓存
            List<T> cachedValue = cacheManager.get(cacheKey, List.class);
            if (cachedValue != null) {
                return cachedValue;
            }
            
            // 缓存未命中，回源数据库
            List<T> result = findAll();
            
            // 把结果写入缓存
            cacheManager.set(cacheKey, result);
            
            return result;
        } catch (Exception e) {
            log.error("Error finding all with caching", e);
            return List.of();
        }
    }
    
    /**
     * 按 ID 列表查询并缓存
     */
    @Override
    @Transactional(readOnly = true)
    public List<T> findAllByIdCached(Iterable<ID> ids) {
        try {
            String cacheKey = buildCacheKey("ids_" + ids.toString());
            
            // 先查缓存
            List<T> cachedValue = cacheManager.get(cacheKey, List.class);
            if (cachedValue != null) {
                return cachedValue;
            }
            
            // 缓存未命中，回源数据库
            List<T> result = findAllById(ids);
            
            // 把结果写入缓存
            cacheManager.set(cacheKey, result);
            
            return result;
        } catch (Exception e) {
            log.error("Error finding all by IDs with caching", e);
            return List.of();
        }
    }
    
    /**
     * 保存并更新缓存
     */
    @Override
    @Transactional
    public <S extends T> S saveAndCache(S entity) {
        try {
            // 写入数据库
            S savedEntity = save(entity);
            
            // 更新缓存
            String cacheKey = buildCacheKey(entityInformation.getId(savedEntity));
            cacheManager.set(cacheKey, savedEntity);
            
            // 同时失效 "all" 缓存
            cacheManager.delete(buildCacheKey("all"));
            
            return savedEntity;
        } catch (Exception e) {
            log.error("Error saving with caching", e);
            throw e;
        }
    }
    
    /**
     * 批量保存并更新缓存
     */
    @Override
    @Transactional
    public <S extends T> List<S> saveAllAndCache(Iterable<S> entities) {
        try {
            // 写入数据库
            List<S> savedEntities = saveAll(entities);
            
            // 逐个实体更新缓存
            for (S entity : savedEntities) {
                String cacheKey = buildCacheKey(entityInformation.getId(entity));
                cacheManager.set(cacheKey, entity);
            }
            
            // 失效 "all" 缓存
            cacheManager.delete(buildCacheKey("all"));
            
            return savedEntities;
        } catch (Exception e) {
            log.error("Error saving all with caching", e);
            throw e;
        }
    }
    
    /**
     * 删除并失效缓存
     */
    @Override
    @Transactional
    public void deleteByIdAndEvictCache(ID id) {
        try {
            // 从数据库删除
            deleteById(id);
            
            // 从缓存中剔除
            cacheManager.delete(buildCacheKey(id));
            
            // 同时失效 "all" 缓存
            cacheManager.delete(buildCacheKey("all"));
        } catch (Exception e) {
            log.error("Error deleting by ID with cache eviction", e);
            throw e;
        }
    }
    
    /**
     * 删除实体并失效缓存
     */
    @Override
    @Transactional
    public void deleteAndEvictCache(T entity) {
        try {
            // 删除前先取出 ID
            ID id = (ID) entityInformation.getId(entity);
            
            // 从数据库删除
            delete(entity);
            
            // 从缓存中剔除
            cacheManager.delete(buildCacheKey(id));
            
            // 同时失效 "all" 缓存
            cacheManager.delete(buildCacheKey("all"));
        } catch (Exception e) {
            log.error("Error deleting with cache eviction", e);
            throw e;
        }
    }
    
    /**
     * 批量删除并失效缓存
     */
    @Override
    @Transactional
    public void deleteAllAndEvictCache(Iterable<? extends T> entities) {
        try {
            // 从数据库删除
            deleteAll(entities);
            
            // 逐个实体剔除缓存
            for (T entity : entities) {
                ID id = (ID) entityInformation.getId(entity);
                if (id != null) {
                    cacheManager.delete(buildCacheKey(id));
                }
            }
            
            // 同时失效 "all" 缓存
            cacheManager.delete(buildCacheKey("all"));
        } catch (Exception e) {
            log.error("Error deleting all with cache eviction", e);
            throw e;
        }
    }
    
    /**
     * 删除全部并清空缓存
     */
    @Override
    @Transactional
    public void deleteAllAndEvictCache() {
        try {
            // 从数据库删除
            deleteAll();
            
            // 清空所有缓存
            cacheManager.clear();
        } catch (Exception e) {
            log.error("Error deleting all with cache clearing", e);
            throw e;
        }
    }
    
    /**
     * 构建缓存键
     */
    private String buildCacheKey(Object id) {
        String className = entityInformation.getJavaType().getSimpleName();
        return className + ":" + id;
    }
}