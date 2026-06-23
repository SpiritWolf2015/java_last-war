package com.gzc.just.play.last.war.sceneserver.config;

import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.stereotype.Component;

/**
 * ApplicationContext 提供者：允许非 Spring 管理的类获取 Spring Bean。
 *
 * <p>该类实现了 {@link ApplicationContextAware} 接口，Spring 会自动调用
 * {@link #setApplicationContext(ApplicationContext)} 方法注入上下文。
 */
@Component
public class ApplicationContextProvider implements ApplicationContextAware {

    private static ApplicationContext context;

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) {
        context = applicationContext;
    }

    /**
     * 获取 ApplicationContext 实例。
     *
     * @return ApplicationContext 实例，如果没有初始化则返回 null
     */
    public static ApplicationContext getApplicationContext() {
        return context;
    }

    /**
     * 根据类型获取 Spring Bean。
     *
     * @param clazz Bean 的类型
     * @return Bean 实例，如果没有找到则返回 null
     */
    public static <T> T getBean(Class<T> clazz) {
        if (context == null) {
            return null;
        }
        return context.getBean(clazz);
    }

    /**
     * 根据名称获取 Spring Bean。
     *
     * @param name Bean 的名称
     * @return Bean 实例，如果没有找到则返回 null
     */
    public static Object getBean(String name) {
        if (context == null) {
            return null;
        }
        return context.getBean(name);
    }
}
