package com.gzc.just.play.last.war.common.di;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 可执行 jar 打包契约门禁：7 个带 {@code main()} 的模块 SHALL 声明 shade 打包，
 * 启动与部署脚本 SHALL 统一使用 {@code -exec.jar} 与显式 {@code --mode=ALL_IN_ONE}。
 *
 * <p>scenarioS4：启动链路完整接线，产物 SHALL 可执行；本门禁按配置与脚本文本兜底，
 * 实际产物由 {@code mvn clean install -DskipTests} 后的 {@code java -jar} 冒烟验证。
 */
@DisplayName("可执行 jar 打包契约门禁")
class ExecutableJarPackagingTest {

    private static final String[] MODULES = {
        "login-server", "balance-server", "gate-server", "central-server",
        "scene-server", "robot-client", "all-in-one"
    };

    /** 与 MODULES 下标一一对应的 main 类全限定名。 */
    private static final String[] MAIN_CLASSES = {
        "com.gzc.just.play.last.war.loginserver.LoginServerApplication",
        "com.gzc.just.play.last.war.balanceserver.BalanceServerApplication",
        "com.gzc.just.play.last.war.gateserver.GateServerApplication",
        "com.gzc.just.play.last.war.centralserver.CentralServerApplication",
        "com.gzc.just.play.last.war.sceneserver.SceneServerApplication",
        "com.gzc.just.play.last.war.robotclient.RobotClientApplication",
        "com.gzc.just.play.last.war.allinone.AllInOneApplication"
    };

    private static final String[] SCRIPTS = {
        "scripts/cmd/start-gate-server.bat",
        "scripts/cmd/start-scene-server.bat",
        "scripts/cmd/start-login-server.bat",
        "scripts/cmd/start-central-server.bat",
        "scripts/cmd/start-balance-server.bat",
        "scripts/cmd/start-test-client.bat",
        "scripts/cmd/start-login-server-simple.bat",
        "scripts/shell/start-all.sh",
        "scripts/shell/stop-all.sh",
        "scripts/docker/Dockerfile",
        "scripts/docker/docker-compose.yml",
        "scripts/python/organize_project.py",
        "scripts/docker/update_docker.py"
    };

    private static final String[] START_SCRIPTS = {
        "scripts/cmd/start-gate-server.bat",
        "scripts/cmd/start-scene-server.bat",
        "scripts/cmd/start-login-server.bat",
        "scripts/cmd/start-central-server.bat",
        "scripts/cmd/start-balance-server.bat",
        "scripts/cmd/start-test-client.bat",
        "scripts/cmd/start-login-server-simple.bat",
        "scripts/shell/start-all.sh",
        "scripts/docker/docker-compose.yml",
        "scripts/python/organize_project.py",
        "scripts/docker/update_docker.py"
    };

    /** 7 个模块 SHALL 声明 exec.mainClass 与 shade 插件，root 由 pluginManagement 统一配置。 */
    @Test
    void scenarioS4_allModulesDeclareExecutableJarPackaging() {
        List<String> offenders = new ArrayList<>();
        String root = read("pom.xml");
        if (!root.contains("<artifactId>maven-shade-plugin</artifactId>")
            || !root.contains("<shadedClassifierName>exec</shadedClassifierName>")
            || !root.contains("${exec.mainClass}")
            || !root.contains("ManifestResourceTransformer")) {
            offenders.add("pom.xml root shade config incomplete");
        }
        for (int i = 0; i < MODULES.length; i++) {
            String pom = read(MODULES[i] + "/pom.xml");
            String expected = "<exec.mainClass>" + MAIN_CLASSES[i] + "</exec.mainClass>";
            if (!pom.contains(expected)) {
                offenders.add(MODULES[i] + " missing " + expected);
            }
            if (!pom.contains("<artifactId>maven-shade-plugin</artifactId>")) {
                offenders.add(MODULES[i] + " missing shade plugin declaration");
            }
        }
        assertTrue(offenders.isEmpty(), "executable jar packaging incomplete: " + offenders);
    }

    /** 启动与部署脚本 SHALL 不再引用旧 jar 命名、Spring Boot 启动命令或旧包名。 */
    @Test
    void scenarioS4_scriptsUseExecJarNamingWithoutSpring() {
        List<String> offenders = new ArrayList<>();
        for (String script : SCRIPTS) {
            String content = read(script);
            if (content.contains("-1.0.0.jar")) {
                offenders.add(script + " still references plain -1.0.0.jar");
            }
            if (content.contains("--spring.profiles.active")) {
                offenders.add(script + " still references spring profiles");
            }
            if (content.contains("spring-boot:run")) {
                offenders.add(script + " still uses spring-boot:run");
            }
            if (content.contains("com.lastwar.")) {
                offenders.add(script + " still references legacy package");
            }
            if (!content.contains("-1.0.0-exec.jar")) {
                offenders.add(script + " missing -exec.jar naming");
            }
        }
        assertTrue(offenders.isEmpty(), "scripts still contain stale startup commands: " + offenders);
    }

    /** 启动命令 SHALL 显式传 --mode=ALL_IN_ONE，不依赖无参数默认值。 */
    @Test
    void scenarioS4_startCommandsPassExplicitMode() {
        List<String> offenders = new ArrayList<>();
        for (String script : START_SCRIPTS) {
            if (!read(script).contains("--mode=ALL_IN_ONE")) {
                offenders.add(script + " missing --mode=ALL_IN_ONE");
            }
        }
        assertTrue(offenders.isEmpty(), "start commands lack explicit mode: " + offenders);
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
