package com.gzc.just.play.last.war.robotclient.di;

import com.gzc.just.play.last.war.robotclient.NacosServiceWatcher;
import com.gzc.just.play.last.war.robotclient.RobotClientManager;
import com.gzc.just.play.last.war.robotclient.RobotClientProperties;

/**
 * 机器人客户端进程级单例的显式集合：由启动壳在构造期一次性打包，
 * 经 {@code @BindsInstance} 进入编译期 DI 图。
 *
 * <p>沿用批次 7 的 seed 过渡态：业务类注解清除留 8.2d，本轮先把配置值、外部客户端对象与
 * 现有进程级业务单例显式列出。robot pom 未声明 lombok，故用显式构造器与 getter 代替模板的
 * {@code @Getter @RequiredArgsConstructor}；语义与 scene / balance / login 模板一致。
 * SHALL NOT 提供按类型查询的全局入口，SHALL NOT 在装配期回填字段。
 */
public final class RobotProcessSingletonSeed {

    private final RobotClientProperties properties;

    private final NacosServiceWatcher nacosServiceWatcher;

    private final RobotClientManager robotClientManager;

    /**
     * 构造进程级单例显式集合。
     *
     * @param properties 机器人客户端配置值对象
     * @param nacosServiceWatcher Nacos 服务发现外部客户端
     * @param robotClientManager 机器人客户端业务状态中心
     */
    public RobotProcessSingletonSeed(RobotClientProperties properties, NacosServiceWatcher nacosServiceWatcher,
        RobotClientManager robotClientManager) {
        this.properties = properties;
        this.nacosServiceWatcher = nacosServiceWatcher;
        this.robotClientManager = robotClientManager;
    }

    /**
     * 获取机器人客户端配置值对象。
     *
     * @return 机器人客户端配置值对象
     */
    public RobotClientProperties getProperties() {
        return properties;
    }

    /**
     * 获取 Nacos 服务发现外部客户端。
     *
     * @return Nacos 服务发现外部客户端
     */
    public NacosServiceWatcher getNacosServiceWatcher() {
        return nacosServiceWatcher;
    }

    /**
     * 获取机器人客户端业务状态中心。
     *
     * @return 机器人客户端业务状态中心
     */
    public RobotClientManager getRobotClientManager() {
        return robotClientManager;
    }
}
