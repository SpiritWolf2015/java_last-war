package com.gzc.just.play.last.war.common.compat;

/** 生成主键持有器（无 Spring 依赖的自有等价类型）。 */
public interface KeyHolder {

    /** @return 生成的主键，未生成时返回 null */
    Number getKey();

    /**
     * 记录生成的主键。
     *
     * @param key 生成的主键
     */
    void setKey(Number key);
}
