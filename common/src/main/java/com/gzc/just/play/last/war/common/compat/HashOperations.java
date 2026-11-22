package com.gzc.just.play.last.war.common.compat;

import java.util.Map;

/**
 * 哈希操作视图（无 Spring 依赖的自有等价类型）。
 *
 * @param <H> 哈希键类型
 * @param <HK> 哈希字段类型
 * @param <HV> 哈希值类型
 */
public interface HashOperations<H, HK, HV> {

    /**
     * 写入哈希字段。
     *
     * @param key 哈希键
     * @param hashKey 字段
     * @param value 值
     */
    void put(H key, HK hashKey, HV value);

    /**
     * 读取哈希字段。
     *
     * @param key 哈希键
     * @param hashKey 字段
     * @return 值
     */
    HV get(H key, Object hashKey);

    /**
     * 读取全部字段。
     *
     * @param key 哈希键
     * @return 字段映射
     */
    Map<HK, HV> entries(H key);

    /**
     * 判断哈希字段是否存在。
     *
     * @param key 哈希键
     * @param hashKey 字段
     * @return 是否存在
     */
    Boolean hasKey(H key, Object hashKey);

    /**
     * 删除哈希键或字段。
     *
     * @param key 哈希键
     * @param hashKeys 字段（为空表示删除整键）
     * @return 删除数量
     */
    Long delete(H key, Object... hashKeys);
}
