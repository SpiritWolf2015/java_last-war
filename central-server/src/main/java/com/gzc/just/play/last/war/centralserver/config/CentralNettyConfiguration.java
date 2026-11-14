package com.gzc.just.play.last.war.centralserver.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.gzc.just.play.last.war.centralserver.CentralGsNettyServer;
import com.gzc.just.play.last.war.centralserver.CentralNettyServer;

/**
 * 中心服两个 Netty 服务器的显式 bean 清单（8.2d-2-3 第五子批）。
 *
 * <p>bean 名沿用原 {@code @Component("centralNettyServer")} /
 * {@code @Component("centralGsNettyServer")}，供 all-in-one 按名查找，SHALL NOT 改名；
 * {@code @Value} 端口/主机字段仍由 Spring 对 {@code @Bean} 返回对象处理。
 */
@Configuration
public class CentralNettyConfiguration {

    /** 构造中心服主 Netty 服务器（客户端/GS 端口）。 */
    @Bean("centralNettyServer")
    public CentralNettyServer centralNettyServer() {
        return new CentralNettyServer();
    }

    /** 构造中心服 GS 专用 Netty 服务器（SSPort）。 */
    @Bean("centralGsNettyServer")
    public CentralGsNettyServer centralGsNettyServer() {
        return new CentralGsNettyServer();
    }
}
