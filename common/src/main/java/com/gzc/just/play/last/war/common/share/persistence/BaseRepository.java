package com.gzc.just.play.last.war.common.share.persistence;

import java.io.Serializable;
import java.util.List;

import com.gzc.just.play.last.war.common.share.cache.CacheableRepository;
import com.gzc.just.play.last.war.common.share.data.page.Page;
import com.gzc.just.play.last.war.common.share.data.page.Pageable;

/**
 * 基础数据访问接口
 * 提供通用的数据访问操作
 */
public interface BaseRepository<T, ID extends Serializable> extends CrudRepository<T, ID>, CacheableRepository<T, ID> {

    /**
     * 批量查询并缓存
     */
    List<T> findAllByOrderByIdAsc();

    /**
     * 根据条件分页查询
     */
    Page<T> findByCondition(String condition, Pageable pageable);

    /**
     * 批量插入
     */
    List<T> batchInsert(List<T> entities);

    /**
     * 批量更新
     */
    List<T> batchUpdate(List<T> entities);

    /**
     * 软删除（如果实体支持）
     */
    int softDeleteById(ID id);

    /**
     * 软删除（如果实体支持）
     */
    int softDeleteByIds(Iterable<ID> ids);

    /**
     * 根据条件查询
     */
    List<T> findByCustomCondition(String condition);

    /**
     * 统计总数
     */
    long countAll();
}
