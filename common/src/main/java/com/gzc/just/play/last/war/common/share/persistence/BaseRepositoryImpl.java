package com.gzc.just.play.last.war.common.share.persistence;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.support.JpaEntityInformation;
import org.springframework.data.jpa.repository.support.SimpleJpaRepository;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Root;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 基础数据访问实现类
 */
public class BaseRepositoryImpl<T, ID extends Serializable> extends SimpleJpaRepository<T, ID> implements BaseRepository<T, ID> {

    private static final Logger log = LoggerFactory.getLogger(BaseRepositoryImpl.class);

    private final EntityManager entityManager;
    private final JpaEntityInformation<T, ?> entityInformation;
    
    public BaseRepositoryImpl(JpaEntityInformation<T, ?> entityInformation, EntityManager entityManager) {
        super(entityInformation.getJavaType(), entityManager);
        this.entityManager = entityManager;
        this.entityInformation = entityInformation;
    }
    
    /**
     * 查询全部并按 ID 升序排序
     */
    @Override
    @Transactional(readOnly = true)
    public List<T> findAllByOrderByIdAsc() {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<T> query = cb.createQuery(getDomainClass());
        Root<T> root = query.from(getDomainClass());
        query.orderBy(cb.asc(root.get("id")));
        
        TypedQuery<T> typedQuery = entityManager.createQuery(query);
        return typedQuery.getResultList();
    }
    
    /**
     * 按条件分页查询
     */
    @Override
    @Transactional(readOnly = true)
    public Page<T> findByCondition(String condition, Pageable pageable) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<T> query = cb.createQuery(getDomainClass());
        Root<T> root = query.from(getDomainClass());
        
        // 此处做简化处理，实际应用应解析 condition 并构造查询条件
        if (condition != null && !condition.isEmpty()) {
            // 示例：假定 condition 为 "fieldName:value" 格式
            String[] parts = condition.split(":");
            if (parts.length == 2) {
                String fieldName = parts[0];
                String value = parts[1];
                
                try {
                    // 尝试把值转换为对应类型
                    Object convertedValue = convertValue(value, root.get(fieldName).getJavaType());
                    query.where(cb.equal(root.get(fieldName), convertedValue));
                } catch (Exception e) {
                    log.error("Failed to parse condition: {}", condition, e);
                }
            }
        }
        
        TypedQuery<T> typedQuery = entityManager.createQuery(query);
        
        // 分页设置
        if (pageable.isPaged()) {
            typedQuery.setFirstResult((int) pageable.getOffset());
            typedQuery.setMaxResults(pageable.getPageSize());
        }
        
        List<T> content = typedQuery.getResultList();
        
        // 查询总数
        CriteriaQuery<Long> countQuery = cb.createQuery(Long.class);
        Root<T> countRoot = countQuery.from(getDomainClass());
        countQuery.select(cb.count(countRoot));
        
        // 应用相同的查询条件
        if (condition != null && !condition.isEmpty()) {
            String[] parts = condition.split(":");
            if (parts.length == 2) {
                String fieldName = parts[0];
                String value = parts[1];
                
                try {
                    Object convertedValue = convertValue(value, countRoot.get(fieldName).getJavaType());
                    countQuery.where(cb.equal(countRoot.get(fieldName), convertedValue));
                } catch (Exception e) {
                    log.error("Failed to parse condition for count: {}", condition, e);
                }
            }
        }
        
        Long total = entityManager.createQuery(countQuery).getSingleResult();
        
        return new PageImpl<>(content, pageable, total);
    }
    
    /**
     * 批量插入
     */
    @Override
    @Transactional
    public List<T> batchInsert(List<T> entities) {
        if (entities == null || entities.isEmpty()) {
            return new ArrayList<>();
        }
        
        List<T> result = new ArrayList<>();
        int batchSize = 50; // 批次大小
        int i = 0;
        
        for (T entity : entities) {
            entityManager.persist(entity);
            result.add(entity);
            
            i++;
            if (i % batchSize == 0) {
                // 刷新批次
                entityManager.flush();
                entityManager.clear();
            }
        }
        
        // 刷新剩余实体
        entityManager.flush();
        entityManager.clear();
        
        return result;
    }
    
    /**
     * 批量更新
     */
    @Override
    @Transactional
    public List<T> batchUpdate(List<T> entities) {
        if (entities == null || entities.isEmpty()) {
            return new ArrayList<>();
        }
        
        List<T> result = new ArrayList<>();
        int batchSize = 50; // 批次大小
        int i = 0;
        
        for (T entity : entities) {
            T mergedEntity = entityManager.merge(entity);
            result.add(mergedEntity);
            
            i++;
            if (i % batchSize == 0) {
                // 刷新批次
                entityManager.flush();
                entityManager.clear();
            }
        }
        
        // 刷新剩余实体
        entityManager.flush();
        entityManager.clear();
        
        return result;
    }
    
    /**
     * 软删除（实体支持时）
     */
    @Override
    @Transactional
    public int softDeleteById(ID id) {
        // 检查实体是否支持软删除
        if (!BaseEntity.class.isAssignableFrom(getDomainClass())) {
            log.warn("Entity {} does not support soft delete", getDomainClass().getSimpleName());
            return 0;
        }
        
        try {
            CriteriaBuilder cb = entityManager.getCriteriaBuilder();
            var update = cb.createCriteriaUpdate(getDomainClass());
            Root<T> root = update.from(getDomainClass());
            
            update.set(root.get("deleted"), true);
            update.set(root.get("updateTime"), System.currentTimeMillis());
            update.where(cb.equal(root.get("id"), id));
            
            return entityManager.createQuery(update).executeUpdate();
        } catch (Exception e) {
            log.error("Failed to soft delete entity with id: {}", id, e);
            return 0;
        }
    }
    
    /**
     * 软删除（实体支持时）
     */
    @Override
    @Transactional
    public int softDeleteByIds(Iterable<ID> ids) {
        // 检查实体是否支持软删除
        if (!BaseEntity.class.isAssignableFrom(getDomainClass())) {
            log.warn("Entity {} does not support soft delete", getDomainClass().getSimpleName());
            return 0;
        }
        
        try {
            CriteriaBuilder cb = entityManager.getCriteriaBuilder();
            var update = cb.createCriteriaUpdate(getDomainClass());
            Root<T> root = update.from(getDomainClass());
            
            update.set(root.get("deleted"), true);
            update.set(root.get("updateTime"), System.currentTimeMillis());
            update.where(root.get("id").in(ids));
            
            return entityManager.createQuery(update).executeUpdate();
        } catch (Exception e) {
            log.error("Failed to soft delete entities", e);
            return 0;
        }
    }
    
    /**
     * 按条件查询
     */
    @Override
    @Transactional(readOnly = true)
    public List<T> findByCustomCondition(String condition) {
        // 此处做简化处理，实际应用应根据 condition 动态构造查询
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<T> query = cb.createQuery(getDomainClass());
        Root<T> root = query.from(getDomainClass());
        
        // 应用查询条件（简化示例）
        if (condition != null && !condition.isEmpty()) {
            // 实际实现应做扩展，支持多种条件格式
            // 此处仅作示例
            try {
                // 假定 condition 是 JPQL 的一部分
                String jpql = "select e from " + getDomainClass().getSimpleName() + " e where " + condition;
                return entityManager.createQuery(jpql, getDomainClass()).getResultList();
            } catch (Exception e) {
                log.error("Failed to parse custom condition: {}", condition, e);
            }
        }
        
        return entityManager.createQuery(query).getResultList();
    }
    
    /**
     * 统计全部数量
     */
    @Override
    @Transactional(readOnly = true)
    public long countAll() {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Long> query = cb.createQuery(Long.class);
        Root<T> root = query.from(getDomainClass());
        query.select(cb.count(root));
        
        return entityManager.createQuery(query).getSingleResult();
    }
    
    /**
     * ---- CacheableRepository 的默认实现 ----
     */
    @Override
    public Optional<T> findByIdCached(ID id) {
        return findById(id);
    }

    @Override
    public List<T> findAllCached() {
        return findAll();
    }

    @Override
    public List<T> findAllByIdCached(Iterable<ID> ids) {
        return findAllById(ids);
    }

    @Override
    public <S extends T> S saveAndCache(S entity) {
        return save(entity);
    }

    @Override
    public <S extends T> List<S> saveAllAndCache(Iterable<S> entities) {
        return saveAll(entities);
    }

    @Override
    public void deleteByIdAndEvictCache(ID id) {
        deleteById(id);
    }

    @Override
    public void deleteAndEvictCache(T entity) {
        delete(entity);
    }

    @Override
    public void deleteAllAndEvictCache(Iterable<? extends T> entities) {
        deleteAll(entities);
    }

    @Override
    public void deleteAllAndEvictCache() {
        deleteAll();
    }

    /**
     * 转换值类型
     */
    private Object convertValue(String value, Class<?> targetType) {
        if (targetType == String.class) {
            return value;
        } else if (targetType == Integer.class || targetType == int.class) {
            return Integer.parseInt(value);
        } else if (targetType == Long.class || targetType == long.class) {
            return Long.parseLong(value);
        } else if (targetType == Boolean.class || targetType == boolean.class) {
            return Boolean.parseBoolean(value);
        } else if (targetType == Double.class || targetType == double.class) {
            return Double.parseDouble(value);
        } else if (targetType == Float.class || targetType == float.class) {
            return Float.parseFloat(value);
        } else {
            // 默认按字符串处理，由 JPA 完成类型转换
            return value;
        }
    }
}