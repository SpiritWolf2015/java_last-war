package com.gzc.just.play.last.war.centralserver.connection;

import java.util.function.LongSupplier;

/** 系统毫秒时钟，替代 System::currentTimeMillis 方法引用（JVM 热更 H2）。 */
public class SystemMillisClock implements LongSupplier {

    @Override
    public long getAsLong() {
        return System.currentTimeMillis();
    }
}
