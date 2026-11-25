package com.gzc.just.play.last.war.common.config;

import lombok.Getter;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

import com.gzc.just.play.last.war.common.layer.process.ProcessPojo;

/**
 * 服务器启动参数载体（进程级 pojo）：由 Picocli 按 {@code @Option} 声明填充。
 *
 * <p>部署形态仍只接受 ALL_IN_ONE / CLUSTER 两个显式值，校验在
 * {@link DeploymentModeFactory#resolveMode(String[])} 完成；本类只做声明式承接，
 * SHALL NOT 在这里写解析或校验逻辑。
 */
@Getter
@Command(name = "lastwar-server", version = "Last War Server 1.0.0",
    description = "Last War game server startup options.")
public class StartupArgs implements ProcessPojo {

    /** 部署形态，默认 ALL_IN_ONE；兼容 {@code --mode=X} 等号形式与 {@code --mode X} 空格形式。 */
    @Option(names = {"--mode", "-m"}, defaultValue = "ALL_IN_ONE",
        paramLabel = "MODE", description = "Deployment mode: ALL_IN_ONE or CLUSTER.")
    private String mode;

    /** 是否请求打印 usage 帮助。 */
    @Option(names = {"--help", "-h"}, usageHelp = true,
        description = "Show this help message and exit.")
    private boolean helpRequested;

    /** 是否请求打印版本信息。 */
    @Option(names = {"--version", "-V"}, versionHelp = true,
        description = "Show version info and exit.")
    private boolean versionRequested;
}
