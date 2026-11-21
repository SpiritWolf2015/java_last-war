package com.gzc.just.play.last.war.centralserver.match.list;

import java.util.function.LongSupplier;

/** 系统秒级时钟，替代构造器的 () -&gt; currentTimeMillis / 1000 lambda（JVM 热更 H2）。 */
public class SystemSecondsClock implements LongSupplier {

    @Override
    public long getAsLong() {
        return System.currentTimeMillis() / 1000;
    }
}
