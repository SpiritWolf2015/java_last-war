package com.gzc.just.play.last.war.common.share.persistence;

import com.gzc.just.play.last.war.common.share.cache.CacheableRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.NoRepositoryBean;
import org.springframework.transaction.annotation.Transactional;

import java.io.Serializable;
import java.util.List;
import java.util.Optional;

/**
 * 基础数据访问接口
 * 提供通用的数据访问操作
 */
@NoRepositoryBean
public interface BaseRepository<T, ID extends Serializable> extends JpaRepository<T, ID>, CacheableRepository<T, ID> {
    
    /**
     * 批量查询并缓存
     */
    @Transactional(readOnly = true)
    List<T> findAllByOrderByIdAsc();
    
    /**
     * 根据条件分页查询
     */
    @Transactional(readOnly = true)
    Page<T> findByCondition(String condition, Pageable pageable);
    
    /**
     * 批量插入
     */
    @Transactional
    List<T> batchInsert(List<T> entities);
    
    /**
     * 批量更新
     */
    @Transactional
    List<T> batchUpdate(List<T> entities);
    
    /**
     * 软删除（如果实体支持）
     */
    @Transactional
    int softDeleteById(ID id);
    
    /**
     * 软删除（如果实体支持）
     */
    @Transactional
    int softDeleteByIds(Iterable<ID> ids);
    
    /**
     * 根据条件查询
     */
    @Transactional(readOnly = true)
    @Query("select e from #{#entityName} e where 1=1 and ?1")
    List<T> findByCustomCondition(String condition);
    
    /**
     * 统计总数
     */
    @Transactional(readOnly = true)
    @Query("select count(e) from #{#entityName} e")
    long countAll();
}
