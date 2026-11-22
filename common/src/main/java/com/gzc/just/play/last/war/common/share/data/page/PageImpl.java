package com.gzc.just.play.last.war.common.share.data.page;

import java.util.List;

/**
 * 分页结果实现（无 Spring 依赖的自有等价类型）。
 *
 * <p>替代 {@code Spring Data PageImpl}。
 *
 * @param <T> 元素类型
 */
public class PageImpl<T> implements Page<T> {

    private final List<T> content;

    private final Pageable pageable;

    private final long total;

    /** 构造空结果页。 */
    public PageImpl(List<T> content) {
        this(content, Pageable.unpaged(), content == null ? 0L : content.size());
    }

    /** 构造带分页信息与总数的结果页。 */
    public PageImpl(List<T> content, Pageable pageable, long total) {
        this.content = content == null ? List.of() : content;
        this.pageable = pageable == null ? Pageable.unpaged() : pageable;
        this.total = total;
    }

    @Override
    public List<T> getContent() {
        return content;
    }

    @Override
    public long getTotalElements() {
        return total;
    }

    @Override
    public int getTotalPages() {
        int size = getSize();
        return size == 0 ? 1 : (int) Math.ceil((double) total / size);
    }

    @Override
    public int getNumber() {
        return pageable.getPageNumber();
    }

    @Override
    public int getSize() {
        return pageable.isPaged() ? pageable.getPageSize() : content.size();
    }

    @Override
    public int getNumberOfElements() {
        return content.size();
    }

    @Override
    public boolean hasNext() {
        return getNumber() + 1 < getTotalPages();
    }

    @Override
    public boolean hasPrevious() {
        return getNumber() > 0;
    }
}
