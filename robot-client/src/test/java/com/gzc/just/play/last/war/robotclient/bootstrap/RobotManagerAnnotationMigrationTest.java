package com.gzc.just.play.last.war.robotclient.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.robotclient.NacosServiceWatcher;
import com.gzc.just.play.last.war.robotclient.RobotClientManager;
import com.gzc.just.play.last.war.robotclient.RobotClientProperties;
import com.gzc.just.play.last.war.robotclient.config.RobotGraphEntryConfiguration;
import com.gzc.just.play.last.war.robotclient.config.RobotServerConfiguration;

/**
 * 8.2d-2-2c 静态门禁：robot 3 个管理器 SHALL NOT 带 @Component，
 * 且 SHALL 由显式清单覆盖、配置绑定注解保留。
 */
@DisplayName("RobotClient：管理器构造型注解清除门禁")
class RobotManagerAnnotationMigrationTest {

    private static final Class<?>[] BUSINESS = {
        RobotClientProperties.class, NacosServiceWatcher.class, RobotClientManager.class
    };

    @Test
    @DisplayName("3 个管理器 SHALL NOT 携带 @Component")
    void managersShallNotCarryComponent() {
        for (Class<?> clazz : BUSINESS) {
            assertNull(clazz.getAnnotation(Component.class), clazz.getSimpleName() + " still @Component");
        }
    }

    @Test
    @DisplayName("RobotClientProperties SHALL 保留 @ConfigurationProperties 绑定注解")
    void propertiesShallKeepConfigurationProperties() {
        ConfigurationProperties annotation = RobotClientProperties.class.getAnnotation(ConfigurationProperties.class);
        assertNotNull(annotation);
        assertEquals("robot.client", annotation.prefix());
    }

    @Test
    @DisplayName("显式清单 SHALL 覆盖全部 3 个管理器")
    void shellConfigurationShallDeclareAllManagers() {
        Set<Class<?>> declared = Arrays.stream(RobotServerConfiguration.class.getDeclaredMethods())
            .filter(method -> method.isAnnotationPresent(Bean.class))
            .map(Method::getReturnType)
            .collect(Collectors.toSet());
        assertEquals(BUSINESS.length, declared.size());
        for (Class<?> clazz : BUSINESS) {
            assertTrue(declared.contains(clazz), clazz.getSimpleName() + " missing @Bean");
        }
    }

    @Test
    @DisplayName("图入口的 RobotClientManager 参数 SHALL 带 @Lazy（断开启动循环依赖）")
    void graphEntryShallInjectLazyManager() throws Exception {
        Method method = RobotGraphEntryConfiguration.class.getMethod("robotProcessGraphEntry",
            RobotClientProperties.class, NacosServiceWatcher.class, RobotClientManager.class);
        assertTrue(method.getParameters()[2].isAnnotationPresent(Lazy.class),
            "robotProcessGraphEntry must inject @Lazy RobotClientManager");
    }
}
