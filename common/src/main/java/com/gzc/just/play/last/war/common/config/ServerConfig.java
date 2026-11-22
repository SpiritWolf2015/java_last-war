package com.gzc.just.play.last.war.common.config;

import java.util.Map;

import lombok.Getter;

import com.gzc.just.play.last.war.common.layer.process.ProcessPojo;

/**
 * 进程级启动配置值对象，聚合 ServerConfig.xml 里的全部键值对。
 *
 * <p>贫血化 POJO：只持有不可变配置快照，类型化取值逻辑由 {@link ServerConfigXml} 承担。
 */
@Getter
public class ServerConfig implements ProcessPojo {

    /** 配置键到文本值的不可变映射。 */
    private final Map<String, String> values;

    /**
     * 构造不可变配置快照。
     *
     * @param values 配置键值映射
     */
    public ServerConfig(Map<String, String> values) {
        this.values = Map.copyOf(values);
    }
}
