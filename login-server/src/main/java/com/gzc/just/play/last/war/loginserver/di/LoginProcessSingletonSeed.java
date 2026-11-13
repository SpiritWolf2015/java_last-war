package com.gzc.just.play.last.war.loginserver.di;

import com.gzc.just.play.last.war.common.registry.ServiceDiscovery;
import com.gzc.just.play.last.war.loginserver.config.SDKConfig;
import com.gzc.just.play.last.war.loginserver.service.AuthService;

/**
 * 登录服进程级单例的显式集合：由启动壳在构造期一次性打包，经 {@code @BindsInstance} 进入编译期 DI 图。
 *
 * <p>沿用批次 7 的 seed 过渡态：业务类注解清除留 8.2d，本轮先把配置值、外部客户端对象与
 * 现有进程级业务单例显式列出。login pom 未声明 lombok，故用显式构造器与 getter 代替模板的
 * {@code @Getter @RequiredArgsConstructor}；语义与 scene / balance 模板一致。
 * SHALL NOT 提供按类型查询的全局入口，SHALL NOT 在装配期回填字段。
 */
public final class LoginProcessSingletonSeed {

    private final SDKConfig sdkConfig;

    private final ServiceDiscovery serviceDiscovery;

    private final AuthService authService;

    /**
     * 构造进程级单例显式集合。
     *
     * @param sdkConfig SDK 平台配置值对象
     * @param serviceDiscovery Nacos 服务发现客户端（启动壳持有的外部客户端对象）
     * @param authService 登录服业务状态中心
     */
    public LoginProcessSingletonSeed(SDKConfig sdkConfig, ServiceDiscovery serviceDiscovery,
        AuthService authService) {
        this.sdkConfig = sdkConfig;
        this.serviceDiscovery = serviceDiscovery;
        this.authService = authService;
    }

    /**
     * 获取 SDK 平台配置值对象。
     *
     * @return SDK 平台配置值对象
     */
    public SDKConfig getSdkConfig() {
        return sdkConfig;
    }

    /**
     * 获取 Nacos 服务发现客户端。
     *
     * @return Nacos 服务发现客户端
     */
    public ServiceDiscovery getServiceDiscovery() {
        return serviceDiscovery;
    }

    /**
     * 获取登录服业务状态中心。
     *
     * @return 登录服业务状态中心
     */
    public AuthService getAuthService() {
        return authService;
    }
}
