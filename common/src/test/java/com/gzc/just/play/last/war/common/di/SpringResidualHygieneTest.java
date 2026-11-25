package com.gzc.just.play.last.war.common.di;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 去 Spring Boot 残留门禁：过时肯定式措辞、失效历史脚本与 Docker 端口映射 SHALL 保持收敛态。
 *
 * <p>对应 change cleanup-spring-boot-residuals 的 spec delta 三个 Scenario（S1 / S2 / S3）。
 */
@DisplayName("去 Spring Boot 残留门禁")
class SpringResidualHygieneTest {

    private static final String[] MODULES = {
        "common", "scene-server", "gate-server", "login-server", "central-server",
        "balance-server", "robot-client", "all-in-one"
    };

    private static final String[] STALE_CLAIMS = {
        "仍由 Spring 构造并带", "由 Spring 容器注入", "Spring 容器装配完成后",
        "多个 Spring ApplicationContext", "Spring Boot 应用，实现必须", "无 Spring 上下文的场景",
        "无 Spring 容器场景", "在 Spring 容器启动时", "含 {@code @Value} 回退",
        "配置绑定由 BPP 处理", "保持原 Spring 默认 bean 名", "依赖对象仍是 Spring 业务 bean",
        "标注了 @Primary", "@ComponentScan", "test profile 下关闭",
        "零 {@code @Autowired} 依赖", "模拟 @Autowired(required=false)",
        "由业务类直接读 Spring 配置", "{@code @Value} 从", "容器里的 bean",
        "无容器场景（单测）", "带 {@code @Profile(\"!test\")}"
    };

    // 2026-11-25 批次 6：balance 端口统一到进程实际监听的 7001，70001 列为历史脏值拒收。
    private static final String[] STALE_PORTS = {"8081", "8082", "8083", "8084", "8085", "70001"};

    private static final String[] REAL_PORTS = {"31001", "40001", "50001", "60001", "7001"};

    // 2026-11-25：organize_project.py 已删除，清单同步为现存部署文件。
    private static final String[] DEPLOY_FILES = {
        "scripts/docker/Dockerfile", "scripts/docker/docker-compose.yml",
        "scripts/docker/update_docker.py"
    };

    /**
     * Scenario S1：生产源码注释 SHALL NOT 把已移除的 Spring 容器机制描述为仍在生效。
     *
     * @throws IOException 读取源码失败时抛出
     */
    @Test
    @DisplayName("S1 过时肯定式措辞清零")
    void scenarioS1_productionCommentsCarryNoStaleSpringClaims() throws IOException {
        List<String> offenders = new ArrayList<>();
        for (String module : MODULES) {
            Path src = repoRoot().resolve(module).resolve("src/main/java");
            if (!Files.isDirectory(src)) {
                continue;
            }
            List<Path> javaFiles = new ArrayList<>();
            collectFiles(src, ".java", javaFiles);
            for (Path file : javaFiles) {
                String content = Files.readString(file, StandardCharsets.UTF_8);
                for (String claim : STALE_CLAIMS) {
                    if (content.contains(claim)) {
                        offenders.add(claim + " @ " + repoRoot().relativize(file));
                    }
                }
            }
        }
        assertTrue(offenders.isEmpty(), "stale Spring claims remain: " + offenders);
    }

    /**
     * Scenario S2：失效历史测试脚本 SHALL 清零，且运维脚本已收敛为单一 Python 入口。
     *
     * <p>2026-11-25 增强：OS 分裂的 .bat / .ps1 / .sh 与 scripts/python/ 下一次性脚本
     * SHALL 全部清零；单一入口 scripts/lastwar.py SHALL 存在且不引用旧启动命令或旧类。
     *
     * @throws IOException 读取脚本失败时抛出
     */
    @Test
    @DisplayName("S2 历史脚本清零且单一入口存在")
    void scenarioS2_legacyTestScriptsAreRemoved() throws IOException {
        assertFalse(Files.exists(repoRoot().resolve("scripts/run_test.bat")),
            "scripts/run_test.bat must be removed");
        assertFalse(Files.exists(repoRoot().resolve("scripts/shell/run_test.sh")),
            "scripts/shell/run_test.sh must be removed");
        assertTrue(Files.isRegularFile(repoRoot().resolve("scripts/lastwar.py")),
            "unified entry scripts/lastwar.py must exist");
        List<String> offenders = new ArrayList<>();
        List<Path> legacy = new ArrayList<>();
        Path scriptsDir = repoRoot().resolve("scripts");
        collectFiles(scriptsDir, ".bat", legacy);
        collectFiles(scriptsDir, ".sh", legacy);
        collectFiles(scriptsDir, ".ps1", legacy);
        for (Path file : legacy) {
            offenders.add("OS-split script remains: " + repoRoot().relativize(file));
        }
        Path pythonDir = repoRoot().resolve("scripts/python");
        if (Files.isDirectory(pythonDir)) {
            List<Path> oneOff = new ArrayList<>();
            collectFiles(pythonDir, ".py", oneOff);
            for (Path file : oneOff) {
                offenders.add("legacy one-off script remains: " + repoRoot().relativize(file));
            }
        }
        String entry = Files.readString(repoRoot().resolve("scripts/lastwar.py"), StandardCharsets.UTF_8);
        if (entry.contains("spring-boot:run")
            || entry.contains("com.gzc.just.play.last.war.robot.client.RobotProtocolClient")) {
            offenders.add("unified entry still references legacy startup command or class");
        }
        assertTrue(offenders.isEmpty(), "legacy script references remain: " + offenders);
    }

    /**
     * Scenario S3：三个部署文件 SHALL 使用真实 TCP 端口映射且保留可执行 jar 打包契约。
     *
     * <p>2026-11-25 批次 6：balance 端口统一到 ServerConfig.xml 的 7001，
     * 历史脏值 70001 由 STALE_PORTS 拒收。
     */
    @Test
    @DisplayName("S3 三个部署文件端口一致")
    void scenarioS3_dockerPortsMatchConfiguredTcpPorts() {
        List<String> offenders = new ArrayList<>();
        for (String rel : DEPLOY_FILES) {
            String content = read(rel);
            for (String port : REAL_PORTS) {
                if (!content.contains(port)) {
                    offenders.add(rel + " missing port " + port);
                }
            }
            for (String stale : STALE_PORTS) {
                if (content.contains(stale)) {
                    offenders.add(rel + " still uses " + stale);
                }
            }
            if (!content.contains("-1.0.0-exec.jar")) {
                offenders.add(rel + " lost -exec.jar naming");
            }
        }
        assertTrue(offenders.isEmpty(), "docker port mapping incomplete: " + offenders);
    }

    /** 递归收集指定后缀的文件，SHALL NOT 使用 lambda 或流式 API。 */
    private static void collectFiles(Path dir, String suffix, List<Path> out) throws IOException {
        if (!Files.isDirectory(dir)) {
            return;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
            for (Path entry : stream) {
                if (Files.isDirectory(entry)) {
                    collectFiles(entry, suffix, out);
                } else if (entry.toString().endsWith(suffix)) {
                    out.add(entry);
                }
            }
        }
    }

    /** 读取仓库内文本文件。 */
    private static String read(String rel) {
        Path path = repoRoot().resolve(rel);
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read " + path, e);
        }
    }

    /** 从当前工作目录向上定位仓库根。 */
    private static Path repoRoot() {
        Path current = Paths.get("").toAbsolutePath();
        for (int i = 0; i < 4 && current != null; i++) {
            if (Files.isRegularFile(current.resolve("common/pom.xml"))
                && Files.isRegularFile(current.resolve("scene-server/pom.xml"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate repo root from " + Paths.get("").toAbsolutePath());
    }
}
