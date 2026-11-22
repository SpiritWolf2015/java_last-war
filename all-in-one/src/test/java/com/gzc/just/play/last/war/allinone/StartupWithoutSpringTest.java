package com.gzc.just.play.last.war.allinone;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.config.DeploymentMode;
import com.gzc.just.play.last.war.common.config.DeploymentModeFactory;
import com.gzc.just.play.last.war.common.config.ServerConfig;
import com.gzc.just.play.last.war.common.config.ServerConfigXml;

/**
 * 去 Spring Boot 第 6 批终态验收：手写 {@code main()} 启动链路与 classpath 零 Spring。
 *
 * <p>scenarioS3：读配置 → 解析部署形态 → 构建显式工厂；classpath 断言替代运行时拉起
 * （Nacos / TCP 端口冒烟留人工）。真红 V3：重新引入 {@code SpringApplication.run} 须失败。
 */
@DisplayName("第 6 批：无 Spring 启动链路门禁")
class StartupWithoutSpringTest {

    /** 手写启动链路 SHALL 在无 Spring classpath 下完成读配置与形态解析。 */
    @Test
    void scenarioS3_manualMainChainBuildsWithoutSpring() {
        DeploymentMode mode = new DeploymentModeFactory().resolveMode(
            new String[]{"--mode=ALL_IN_ONE"});
        assertNotNull(mode);
        ServerConfig config = new ServerConfigXml().load();
        assertNotNull(config);
        assertThrows(ClassNotFoundException.class,
            () -> Class.forName("org.springframework.context.ApplicationContext"));
    }
}
