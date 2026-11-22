package com.gzc.just.play.last.war.common.share.data.page;

import java.util.List;

/**
 * 分页结果契约（无 Spring 依赖的自有等价类型）。
 *
 * <p>替代 {@code Spring Data Page}，仅保留本工程实际调用的方法。
 *
 * @param <T> 元素类型
 */
public interface Page<T> {

    /** @return 当前页内容 */
    List<T> getContent();

    /** @return 总记录数 */
    long getTotalElements();

    /** @return 总页数 */
    int getTotalPages();

    /** @return 当前页码 */
    int getNumber();

    /** @return 每页条数 */
    int getSize();

    /** @return 当前页元素数 */
    int getNumberOfElements();

    /** @return 是否有下一页 */
    boolean hasNext();

    /** @return 是否有上一页 */
    boolean hasPrevious();
}
