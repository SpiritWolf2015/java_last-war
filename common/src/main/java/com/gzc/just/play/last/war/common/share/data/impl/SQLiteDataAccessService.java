package com.gzc.just.play.last.war.common.share.data.impl;

import java.io.Serializable;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import jakarta.transaction.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.common.share.data.DataAccessService;
import com.gzc.just.play.last.war.common.share.data.DatabaseType;
import com.gzc.just.play.last.war.common.share.data.TransactionalOperation;
import com.gzc.just.play.last.war.common.share.data.page.Page;
import com.gzc.just.play.last.war.common.share.data.page.PageImpl;
import com.gzc.just.play.last.war.common.share.data.page.Pageable;

/**
 * SQLite数据访问服务实现
 * 为All-in-One开发模式提供SQLite数据库支持
 */
@Transactional
public class SQLiteDataAccessService implements DataAccessService, ProcessService {

    private static final Logger LOGGER = LoggerFactory.getLogger(SQLiteDataAccessService.class);

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public <T, I extends Serializable> Optional<T> findById(Class<T> entityClass, I id) {
        try {
            T entity = entityManager.find(entityClass, id);
            return Optional.ofNullable(entity);
        } catch (Exception e) {
            LOGGER.error("Failed to find entity by id: entityClass={}, id={}", entityClass.getSimpleName(), id, e);
            return Optional.empty();
        }
    }

    @Override
    public <T> T save(T entity) {
        try {
            if (entityManager.contains(entity)) {
                return entityManager.merge(entity);
            } else {
                entityManager.persist(entity);
                entityManager.flush(); // 确保ID生成
                return entity;
            }
        } catch (Exception e) {
            LOGGER.error("Failed to save entity: entity={}", entity, e);
            throw new RuntimeException("Failed to save entity", e);
        }
    }

    @Override
    public <T> List<T> saveAll(Iterable<T> entities) {
        try {
            List<T> savedEntities = new java.util.ArrayList<>();
            for (T entity : entities) {
                savedEntities.add(save(entity));
            }
            return savedEntities;
        } catch (Exception e) {
            LOGGER.error("Failed to batch save entities", e);
            throw new RuntimeException("Failed to batch save entities", e);
        }
    }

    @Override
    public <T> void delete(T entity) {
        try {
            entityManager.remove(entityManager.contains(entity) ? entity : entityManager.merge(entity));
        } catch (Exception e) {
            LOGGER.error("Failed to delete entity: entity={}", entity, e);
            throw new RuntimeException("Failed to delete entity", e);
        }
    }

    @Override
    public <I extends Serializable> void deleteById(Class<?> entityClass, I id) {
        try {
            Object entity = entityManager.find(entityClass, id);
            if (entity != null) {
                entityManager.remove(entity);
            }
        } catch (Exception e) {
            LOGGER.error("Failed to delete entity by id: entityClass={}, id={}", entityClass.getSimpleName(), id, e);
            throw new RuntimeException("Failed to delete entity by id", e);
        }
    }

    @Override
    public <T> List<T> findAll(Class<T> entityClass) {
        try {
            String jpql = "SELECT e FROM " + entityClass.getSimpleName() + " e";
            TypedQuery<T> query = entityManager.createQuery(jpql, entityClass);
            return query.getResultList();
        } catch (Exception e) {
            LOGGER.error("Failed to query all entities: entityClass={}", entityClass.getSimpleName(), e);
            return Collections.emptyList();
        }
    }

    @Override
    public <T> Page<T> findAll(Class<T> entityClass, Pageable pageable) {
        try {
            // 查询总数
            String countJpql = "SELECT COUNT(e) FROM " + entityClass.getSimpleName() + " e";
            Query countQuery = entityManager.createQuery(countJpql);
            long total = (Long) countQuery.getSingleResult();

            // 查询数据
            String jpql = "SELECT e FROM " + entityClass.getSimpleName() + " e";
            TypedQuery<T> query = entityManager.createQuery(jpql, entityClass);
            query.setFirstResult((int) pageable.getOffset());
            query.setMaxResults(pageable.getPageSize());

            List<T> content = query.getResultList();

            return new PageImpl<>(content, pageable, total);
        } catch (Exception e) {
            LOGGER.error("Failed to query entities with pagination: entityClass={}", entityClass.getSimpleName(), e);
            return new PageImpl<>(Collections.emptyList());
        }
    }

    @Override
    public <T, I extends Serializable> List<T> findAllById(Class<T> entityClass, Iterable<I> ids) {
        try {
            if (!ids.iterator().hasNext()) {
                return Collections.emptyList();
            }

            String jpql = "SELECT e FROM " + entityClass.getSimpleName() + " e WHERE e.id IN :ids";
            TypedQuery<T> query = entityManager.createQuery(jpql, entityClass);
            query.setParameter("ids", ids);

            return query.getResultList();
        } catch (Exception e) {
            LOGGER.error("Failed to query entities by id list: entityClass={}", entityClass.getSimpleName(), e);
            return Collections.emptyList();
        }
    }

    @Override
    public <T, I extends Serializable> boolean existsById(Class<T> entityClass, I id) {
        try {
            String jpql = "SELECT COUNT(e) > 0 FROM " + entityClass.getSimpleName() + " e WHERE e.id = :id";
            Query query = entityManager.createQuery(jpql);
            query.setParameter("id", id);

            return (Boolean) query.getSingleResult();
        } catch (Exception e) {
            LOGGER.error("Failed to check entity existence: entityClass={}, id={}", entityClass.getSimpleName(), id, e);
            return false;
        }
    }

    @Override
    public <T> long count(Class<T> entityClass) {
        try {
            String jpql = "SELECT COUNT(e) FROM " + entityClass.getSimpleName() + " e";
            Query query = entityManager.createQuery(jpql);

            return (Long) query.getSingleResult();
        } catch (Exception e) {
            LOGGER.error("Failed to count entities: entityClass={}", entityClass.getSimpleName(), e);
            return 0;
        }
    }

    @Override
    public <T> List<T> executeQuery(String query, Class<T> resultClass, Object... params) {
        try {
            TypedQuery<T> jpaQuery = entityManager.createQuery(query, resultClass);

            for (int i = 0; i < params.length; i++) {
                jpaQuery.setParameter(i + 1, params[i]);
            }

            return jpaQuery.getResultList();
        } catch (Exception e) {
            LOGGER.error("Failed to execute custom query: query={}", query, e);
            return Collections.emptyList();
        }
    }

    @Override
    public int executeUpdate(String updateQuery, Object... params) {
        try {
            Query query = entityManager.createQuery(updateQuery);

            for (int i = 0; i < params.length; i++) {
                query.setParameter(i + 1, params[i]);
            }

            return query.executeUpdate();
        } catch (Exception e) {
            LOGGER.error("Failed to execute custom update: updateQuery={}", updateQuery, e);
            throw new RuntimeException("Failed to execute custom update", e);
        }
    }

    @Override
    public void beginTransaction() {
        // JPA会自动管理事务，此方法仅用于兼容接口
        LOGGER.debug("Begin transaction (managed by SQLite)");
    }

    @Override
    public void commitTransaction() {
        // JPA会自动管理事务，此方法仅用于兼容接口
        LOGGER.debug("Commit transaction (managed by SQLite)");
    }

    @Override
    public void rollbackTransaction() {
        // JPA会自动管理事务，此方法仅用于兼容接口
        LOGGER.debug("Rollback transaction (managed by SQLite)");
    }

    @Override
    public <T> T executeInTransaction(TransactionalOperation<T> operation) {
        try {
            return operation.execute();
        } catch (Exception e) {
            LOGGER.error("Failed to execute transaction", e);
            throw new RuntimeException("Failed to execute transaction", e);
        }
    }

    @Override
    public DatabaseType getDatabaseType() {
        return DatabaseType.SQLITE;
    }
}
