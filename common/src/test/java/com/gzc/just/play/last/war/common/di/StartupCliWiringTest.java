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
 * S5：七个手写 main() SHALL 在解析部署形态之前统一接入 ServerStartup 的 help / version 门面。
 *
 * <p>对应 change adopt-picocli-and-unify-scripts 的 unified... / startup-cli-options Scenario S5；
 * 真红验证：删掉任一 main() 的 handleHelpAndVersion 调用，本测试 SHALL FAIL。
 */
@DisplayName("启动入口：七个 main 统一接入 help/version 门面")
class StartupCliWiringTest {

    private static final String[] MAIN_SOURCES = {
        "login-server/src/main/java/com/gzc/just/play/last/war/loginserver/LoginServerApplication.java",
        "gate-server/src/main/java/com/gzc/just/play/last/war/gateserver/GateServerApplication.java",
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/SceneServerApplication.java",
        "central-server/src/main/java/com/gzc/just/play/last/war/centralserver/CentralServerApplication.java",
        "balance-server/src/main/java/com/gzc/just/play/last/war/balanceserver/BalanceServerApplication.java",
        "robot-client/src/main/java/com/gzc/just/play/last/war/robotclient/RobotClientApplication.java",
        "all-in-one/src/main/java/com/gzc/just/play/last/war/allinone/AllInOneApplication.java"
    };

    /** S5：每个 main 都声明门面变量、调用门面方法，并在解析形态之前短路。 */
    @Test
    void scenarioS5_allSevenMainsWireStartupFacade() {
        List<String> offenders = new ArrayList<>();
        for (String rel : MAIN_SOURCES) {
            String content = read(rel);
            if (!content.contains("import com.gzc.just.play.last.war.common.config.ServerStartup;")) {
                offenders.add(rel + " missing ServerStartup import");
            }
            if (!content.contains("handleHelpAndVersion(args)")) {
                offenders.add(rel + " missing handleHelpAndVersion call");
            }
            int gate = content.indexOf("if (startup.handleHelpAndVersion(args))");
            int resolve = content.indexOf("resolveMode(args)");
            if (gate < 0 || resolve < 0 || gate > resolve) {
                offenders.add(rel + " help/version gate is not before resolveMode");
            }
        }
        assertTrue(offenders.isEmpty(), "startup CLI wiring incomplete: " + offenders);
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
