package com.gzc.just.play.last.war.common.share.data.page;

/**
 * 分页请求值对象（无 Spring 依赖的自有等价类型）。
 *
 * <p>替代 {@code Spring Data Pageable}，仅保留本工程实际调用的
 * {@code isPaged()} / {@code getPageNumber()} / {@code getPageSize()} / {@code getOffset()}。
 */
public final class Pageable {

    private static final Pageable UNPAGED = new Pageable(0, Integer.MAX_VALUE, false);

    private final int pageNumber;

    private final int pageSize;

    private final boolean paged;

    private Pageable(int pageNumber, int pageSize, boolean paged) {
        this.pageNumber = pageNumber;
        this.pageSize = pageSize;
        this.paged = paged;
    }

    /** 构造分页请求。 */
    public static Pageable of(int pageNumber, int pageSize) {
        return new Pageable(pageNumber, pageSize, true);
    }

    /** 返回不分页请求。 */
    public static Pageable unpaged() {
        return UNPAGED;
    }

    /** @return 是否分页 */
    public boolean isPaged() {
        return paged;
    }

    /** @return 页码（从 0 开始） */
    public int getPageNumber() {
        return pageNumber;
    }

    /** @return 每页条数 */
    public int getPageSize() {
        return pageSize;
    }

    /** @return 起始偏移量 */
    public long getOffset() {
        return (long) pageNumber * pageSize;
    }

    /** @return 指定页码的新请求 */
    public Pageable withPage(int newPageNumber) {
        return new Pageable(newPageNumber, pageSize, paged);
    }
}
