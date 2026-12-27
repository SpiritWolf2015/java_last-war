package com.gzc.just.play.last.war.common.config;

import java.util.Collection;
import java.util.Map;
import javax.inject.Inject;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.common.registry.ExplicitHandlerCollection;

/**
 * 进程级配置值对象构造入口（dao 独占 pojo 所有权）。
 */
public class ProcessConfigFactoryDao implements ProcessDao {

    @Inject
    public ProcessConfigFactoryDao() {
    }

    /** 构造服务器配置值对象。 */
    public static ServerConfig serverConfig(Map<String, String> values) {
        return new ServerConfig(values);
    }

    /** 构造启动参数值对象。 */
    public static StartupArgs startupArgs() {
        return new StartupArgs();
    }

    /** 构造显式处理器集合值对象。 */
    public static ExplicitHandlerCollection explicitHandlerCollection(
            Collection<SimpleMessageHandler> handlers) {
        return new ExplicitHandlerCollection(handlers);
    }

}
