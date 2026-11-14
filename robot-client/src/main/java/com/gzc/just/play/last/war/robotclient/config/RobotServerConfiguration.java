package com.gzc.just.play.last.war.robotclient.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.gzc.just.play.last.war.robotclient.NacosServiceWatcher;
import com.gzc.just.play.last.war.robotclient.RobotClientManager;
import com.gzc.just.play.last.war.robotclient.RobotClientProperties;

/**
 * 机器人客户端进程级管理器的显式 bean 清单（8.2d-2-2c 子批）。
 *
 * <p>3 个类的 {@code @Component} 已清除，改由本配置类显式构造；
 * {@code @Autowired} 字段仍由 Spring 对 {@code @Bean} 返回对象处理，
 * SHALL NOT 引入双轨入口。
 *
 * <p>{@code RobotClientProperties} 类上的
 * {@code @ConfigurationProperties(prefix = "robot.client")} 保留，
 * 由 {@code ConfigurationPropertiesBindingPostProcessor} 对 @Bean 返回对象绑定；
 * 绑定生效情况留 8.2c-8b 启动冒烟确认，SHALL NOT 在本批额外加方法级注解造成重复绑定。
 */
@Configuration
public class RobotServerConfiguration {

    /** 构造机器人客户端配置值对象（配置绑定由 BPP 处理）。 */
    @Bean
    public RobotClientProperties robotClientProperties() {
        return new RobotClientProperties();
    }

    /** 构造 Nacos 服务监听器。 */
    @Bean
    public NacosServiceWatcher nacosServiceWatcher() {
        return new NacosServiceWatcher();
    }

    /** 构造机器人客户端管理器。 */
    @Bean
    public RobotClientManager robotClientManager() {
        return new RobotClientManager();
    }
}
