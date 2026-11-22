package com.gzc.just.play.last.war.common.share.data;

import java.io.Serializable;

import com.gzc.just.play.last.war.common.share.persistence.CrudRepository;
/** 支持缓存的 Repository 接口。 */
public interface CachedRepository<T, I extends Serializable> extends CrudRepository<T, I> {

    T findByIdCached(I id);

    java.util.List<T> findAllCached();

    java.util.List<T> findAllByIdCached(java.lang.Iterable<I> ids);

    <S extends T> S saveAndCache(S entity);

    <S extends T> java.util.List<S> saveAllAndCache(java.lang.Iterable<S> entities);

    void deleteByIdAndEvictCache(I id);

    void deleteAndEvictCache(T entity);

    void deleteAllAndEvictCache(java.lang.Iterable<? extends T> entities);

    void deleteAllAndEvictCache();

    void evictCache(I id);

    void evictAllCache();
}
