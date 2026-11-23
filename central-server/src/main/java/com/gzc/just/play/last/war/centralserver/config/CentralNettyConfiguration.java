package com.gzc.just.play.last.war.centralserver.config;

import com.gzc.just.play.last.war.centralserver.CentralGsNettyServer;
import com.gzc.just.play.last.war.centralserver.CentralNettyServer;

/**
 * 中心服两个 Netty 服务器的显式工厂清单（8.2d-2-3 第五子批）。
 *
 * <p>bean 名沿用原显式名，SHALL NOT 改名；主端口与 GS 专用端口由
 * {@code CentralRuntimeBootstrap} 分别经基类 {@code configure} 显式注入。
 */
public class CentralNettyConfiguration {

    /** 构造中心服主 Netty 服务器（客户端/GS 端口）。 */
    public CentralNettyServer centralNettyServer() {
        return new CentralNettyServer();
    }

    /** 构造中心服 GS 专用 Netty 服务器（SSPort）。 */
    public CentralGsNettyServer centralGsNettyServer() {
        return new CentralGsNettyServer();
    }
}
