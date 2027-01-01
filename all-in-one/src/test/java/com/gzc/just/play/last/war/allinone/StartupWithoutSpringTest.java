package com.gzc.just.play.last.war.allinone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.allinone.bootstrap.AllInOneRuntimeBootstrap;
import com.gzc.just.play.last.war.common.config.DeploymentMode;
import com.gzc.just.play.last.war.common.config.DeploymentModeFactory;
import com.gzc.just.play.last.war.common.config.ProcessConfigFactoryDao;
import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.config.ServerConfigXml;

/**
 * 去 Spring Boot 终态验收：手写 {@code main()} 启动链路完成
 * 「读配置 → 构建装配图 → 启动 → 关闭」全链路，且 classpath 零 Spring。
 *
 * <p>scenarioS3：以 {@code lastwar.netty.auto-start=false} 的可控快照真正拉起
 * {@link AllInOneRuntimeBootstrap}，断言装配图已构建、classpath 零 Spring、关闭显式完成；
 * 真红 V1：破坏装配图注册须失败，真红 V5：重新引入 {@code SpringApplication.run} 须失败。
 *
 * <p>S4 / S5 / S6 追溯（本 change 的 delta spec 新增 scenario，均由既有门禁承担）：
 * <ul>
 *   <li>S4 启动链路完整接线 → {@code AllInOneRuntimeWiringTest#scenarioS4} 与各服
 *       {@code XxxRuntimeWiringTest}；</li>
 *   <li>S5 生命周期回调显式化 → {@code NoContainerLifecycleAnnotationsTest#scenarioS5_*}；</li>
 *   <li>S6 网络监听开关可控 → {@code AllInOneRuntimeWiringTest#scenarioS6} 与
 *       {@code ExecutableJarPackagingTest#scenarioS4_*}（产物可启动）。</li>
 * </ul>
 */
@DisplayName("终态：无 Spring 全链路启动门禁")
class StartupWithoutSpringTest {

    /** 手写启动链路 SHALL 完成读配置 → 装配图 → 启动 → 关闭，且 classpath 零 Spring。 */
    @Test
    void scenarioS3_manualMainChainBuildsWithoutSpring() throws Exception {
        DeploymentMode mode = new DeploymentModeFactory(new ProcessConfigFactoryDao()).resolveMode(
            new String[]{"--mode=ALL_IN_ONE"});
        ServerConfig loaded = new ServerConfigXml().load();
        assertTrue(!loaded.getValues().isEmpty(), "XML config must be loaded");

        ServerConfig config = new ServerConfig(Map.of("lastwar.netty.auto-start", "false"));
        AllInOneRuntimeBootstrap bootstrap = new AllInOneRuntimeBootstrap();
        bootstrap.start(config, mode);

        Field field = AllInOneRuntimeBootstrap.class.getDeclaredField("runtimeBootstraps");
        field.setAccessible(true);
        Map<?, ?> registered = (Map<?, ?>) field.get(bootstrap);
        assertEquals(5, registered.size(), "all five server runtimes must be registered by the graph");

        assertThrows(ClassNotFoundException.class,
            () -> Class.forName("org.springframework.context.ApplicationContext"));

        bootstrap.close();
    }
}
