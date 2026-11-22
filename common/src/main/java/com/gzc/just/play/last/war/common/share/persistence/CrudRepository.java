package com.gzc.just.play.last.war.common.share.persistence;

import java.util.List;
import java.util.Optional;

import com.gzc.just.play.last.war.common.share.data.page.Page;
import com.gzc.just.play.last.war.common.share.data.page.Pageable;

/**
 * 仓储 CRUD 契约（无 Spring 依赖的自有等价类型）。
 *
 * <p>替代 {@code Spring Data JpaRepository}：保留派生查询接口
 * {@code extends} 时所需的标准 CRUD 方法签名，令各业务仓储接口与调用点在去 Spring 后保持编译兼容。
 * 具体持久化实现由手写 JDBC 仓储 / 编译期 DI 图提供，本接口不承载框架代理语义。
 *
 * @param <T> 实体类型
 * @param <I> 主键类型
 */
public interface CrudRepository<T, I> {

    /** @return 保存后的实体 */
    <S extends T> S save(S entity);

    /** @return 批量保存结果 */
    <S extends T> List<S> saveAll(Iterable<S> entities);

    /** @return 按主键查询 */
    Optional<T> findById(I id);

    /** @return 主键是否存在 */
    boolean existsById(I id);

    /** @return 全部实体 */
    List<T> findAll();

    /** @return 按主键列表查询 */
    List<T> findAllById(Iterable<I> ids);

    /** @return 总数 */
    long count();

    /** 按主键删除。 */
    void deleteById(I id);

    /** 删除实体。 */
    void delete(T entity);

    /** 批量删除实体。 */
    void deleteAll(Iterable<? extends T> entities);

    /** 删除全部。 */
    void deleteAll();

    /** 按主键列表删除。 */
    void deleteAllById(Iterable<? extends I> ids);

    /** 刷新挂起的写操作。 */
    void flush();

    /** @return 保存并刷新 */
    <S extends T> S saveAndFlush(S entity);

    /** @return 按主键取引用 */
    T getById(I id);

    /** @return 分页查询 */
    Page<T> findAll(Pageable pageable);
}
