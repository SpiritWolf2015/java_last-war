package com.gzc.just.play.last.war.common.config;

import javax.inject.Inject;
import javax.inject.Singleton;

import picocli.CommandLine;

import com.gzc.just.play.last.war.common.layer.process.ProcessController;

/**
 * 进程启动入口门面：在真正启动服务之前处理 help / version 元参数。
 *
 * <p>命中时向标准输出打印 usage 或版本信息并返回 {@code true}，调用方 SHALL 直接返回，
 * SHALL NOT 启动 Netty 监听、注册 Nacos 或创建数据目录；未命中时返回 {@code false} 继续启动链路。
 */
@Singleton
public class ServerStartup implements ProcessController {

    /** 进程级配置值对象构造入口，由编译期图注入。 */
    private final DeploymentModeFactory deploymentModeFactory;

    /** 由图构造的默认实例。 */
    @Inject
    public ServerStartup(DeploymentModeFactory deploymentModeFactory) {
        this.deploymentModeFactory = deploymentModeFactory;
    }

    /**
     * 处理 help / version 元参数。
     *
     * @param args 启动参数
     * @return 是否已打印 help / version 而应短路退出
     */
    public boolean handleHelpAndVersion(String[] args) {
        StartupArgs startupArgs = deploymentModeFactory.startupArgs();
        CommandLine commandLine = new CommandLine(startupArgs);
        String[] safeArgs = args == null ? new String[0] : args;
        commandLine.parseArgs(safeArgs);
        if (startupArgs.isHelpRequested()) {
            commandLine.usage(System.out);
            return true;
        }
        if (startupArgs.isVersionRequested()) {
            commandLine.printVersionHelp(System.out);
            return true;
        }
        return false;
    }
}
