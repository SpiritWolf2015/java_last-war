package com.gzc.just.play.last.war.sceneserver.util;

import java.util.function.Function;

/** 载荷不含 userId 时的统一解析器：返回 {@code null}，由 ctx / 路由层提供，属预期结果而非错误。 */
public class NullUserIdResolver implements Function<byte[], Long> {

    @Override
    public Long apply(byte[] data) {
        return null;
    }
}
