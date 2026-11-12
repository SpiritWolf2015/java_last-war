package com.gzc.just.play.last.war.common.serializer;

/**
 * 声明式反序列化配置来源标记接口。
 *
 * <p>实现该接口的配置类由依赖图或启动壳在构造期作为显式集合提供给
 * {@code MessageDeserializerScanner}；注册表 SHALL NOT 在运行时按类型扫描或反查容器生成集合。
 * 接口按 ISP 保持为空标记，不声明任何方法。
 */
public interface DeserializerConfigSource {
}
