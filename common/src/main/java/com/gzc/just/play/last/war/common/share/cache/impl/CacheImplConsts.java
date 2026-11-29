package com.gzc.just.play.last.war.common.share.cache.impl;

/** CacheImplConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class CacheImplConsts {

    // 默认缓存配置
    public static final long DEFAULT_MAXIMUM_SIZE = 10000;

    public static final long DEFAULT_EXPIRE_AFTER_WRITE = 300; // 5分钟

    public static final long DEFAULT_EXPIRE_AFTER_ACCESS = 180; // 3分钟

    /** 默认过期秒数，与 CaffeineCacheService 对齐。 */
    public static final long DEFAULT_EXPIRE_SECONDS = 300L;

    private CacheImplConsts() {
    }
}
