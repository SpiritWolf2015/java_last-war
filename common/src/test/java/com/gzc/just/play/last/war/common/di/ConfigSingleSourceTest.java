package com.gzc.just.play.last.war.common.di;

import static org.junit.jupiter.api.Assertions.assertFalse;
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
 * 配置单一来源门禁（S14-S17，见 change adopt-picocli-and-unify-scripts 批次 6）。
 *
 * <p>balance 端口以 ServerConfig.xml 的 7001、SQLite 库文件名以 dev.db 为唯一真值。
 * 本门禁只扫描生效口径文件（配置、代码镜像、Docker 部署、运维脚本、生效口径文档），
 * SHALL NOT 把历史 docs 正文或 openspec 归档产物纳入断言（按只增不改留档）。
 */
@DisplayName("配置单一来源：balance 端口与 SQLite 库文件名")
class ConfigSingleSourceTest {

    /** 生效口径文件：SHALL 含真值、SHALL NOT 含历史脏值。 */
    private static final String[] EFFECTIVE_SOURCES = {
        "common/src/main/resources/ServerConfig.xml",
        "all-in-one/src/main/java/com/gzc/just/play/last/war/allinone/orchestration/ServerType.java",
        "balance-server/src/main/java/com/gzc/just/play/last/war/balanceserver/bootstrap/BalanceRuntimeBootstrap.java",
        "central-server/src/main/java/com/gzc/just/play/last/war/centralserver/bootstrap/CentralRuntimeBootstrap.java",
        "scripts/docker/Dockerfile",
        "scripts/docker/docker-compose.yml",
        "scripts/docker/update_docker.py",
        "scripts/lastwar.py",
        "README.md",
        "CODEBUDDY.md",
        "all-in-one/README.md",
        "docs/topics/nacos/01-服务发现-Nacos集成.md"
    };

    /** 历史脏值：SHALL NOT 在生效口径中出现。 */
    private static final String[] STALE_VALUES = {"70001", "lastwar_dev.db"};

    /** S14 / S15：ServerConfig.xml 与 ServerType 的 balance 端口 SHALL 为 7001，Docker 映射同步。 */
    @Test
    void scenarioS14_balancePortIsSingleSourcedAt7001() {
        String config = read("common/src/main/resources/ServerConfig.xml");
        assertTrue(config.contains("<balance.server.port>7001</balance.server.port>"),
            "ServerConfig.xml must declare balance.server.port=7001");
        String serverType = read("all-in-one/src/main/java/com/gzc/just/play/last/war/allinone/orchestration/ServerType.java");
        assertTrue(serverType.contains("BALANCE_SERVER(\"balance\", 7001)"),
            "ServerType mirror must use 7001");
        String bootstrap = read("balance-server/src/main/java/com/gzc/just/play/last/war/balanceserver/bootstrap/BalanceRuntimeBootstrap.java");
        assertTrue(bootstrap.contains("7001"), "BalanceRuntimeBootstrap default must be 7001");
        String compose = read("scripts/docker/docker-compose.yml");
        assertTrue(compose.contains("\"7001:7001\""), "compose balance mapping must be 7001:7001");
        String dockerfile = read("scripts/docker/Dockerfile");
        assertTrue(dockerfile.contains("EXPOSE 31001 40001 50001 60001 7001"),
            "Dockerfile EXPOSE must end with 7001");
        String generator = read("scripts/docker/update_docker.py");
        assertTrue(generator.contains("EXPOSE 31001 40001 50001 60001 7001"),
            "generator EXPOSE must end with 7001");
        assertTrue(generator.contains("\"7001:7001\""), "generator compose mapping must be 7001:7001");
        String entry = read("scripts/lastwar.py");
        assertTrue(entry.contains("\"balance-server\": 7001"), "unified entry PORTS must use 7001");
        assertFalse(entry.contains("DOCKER_HOST_PORTS"), "no second host-port table is allowed");
    }

    /** S15：门禁 SHALL 拒绝端口回退到历史脏值 70001。 */
    @Test
    void scenarioS15_stalePortIsRejectedInEffectiveSources() {
        List<String> offenders = new ArrayList<>();
        for (String rel : EFFECTIVE_SOURCES) {
            String content = read(rel);
            if (content.contains("70001")) {
                offenders.add(rel + " still uses stale port 70001");
            }
        }
        assertTrue(offenders.isEmpty(), "stale balance port remains: " + offenders);
        String gate = read("common/src/test/java/com/gzc/just/play/last/war/common/di/SpringResidualHygieneTest.java");
        assertTrue(gate.contains("\"7001\"}"), "REAL_PORTS must end with 7001");
        assertTrue(gate.contains("\"70001\""), "STALE_PORTS must reject 70001");
    }

    /** S16：SQLite 库文件名 SHALL 以 dev.db 为单一来源，clean-db 覆盖伴随文件。 */
    @Test
    void scenarioS16_dbNameIsSingleSourcedAtDevDb() {
        String config = read("common/src/main/resources/ServerConfig.xml");
        assertTrue(config.contains("<sqlite.database.path>./data/dev.db</sqlite.database.path>"),
            "ServerConfig.xml must declare ./data/dev.db");
        String bootstrap = read("central-server/src/main/java/com/gzc/just/play/last/war/centralserver/bootstrap/CentralRuntimeBootstrap.java");
        assertTrue(bootstrap.contains("\"./data/dev.db\""),
            "CentralRuntimeBootstrap default must be ./data/dev.db");
        String entry = read("scripts/lastwar.py");
        assertTrue(entry.contains("DB_BASENAMES = (\"dev.db\",)"),
            "unified entry must use the single dev.db name");
        assertTrue(entry.contains("-wal") && entry.contains("-shm"),
            "clean-db must still cover -wal / -shm companions");
        String readme = read("README.md");
        assertTrue(readme.contains("jdbc:sqlite:./data/dev.db"), "README must use dev.db");
        String codebuddy = read("CODEBUDDY.md");
        assertTrue(codebuddy.contains("jdbc:sqlite:./data/dev.db"), "CODEBUDDY must use dev.db");
    }

    /** S17：门禁 SHALL 拒绝 DB 文件名回退到历史脏值 lastwar_dev.db。 */
    @Test
    void scenarioS17_staleDbNameIsRejectedInEffectiveSources() {
        List<String> offenders = new ArrayList<>();
        for (String rel : EFFECTIVE_SOURCES) {
            String content = read(rel);
            for (String stale : STALE_VALUES) {
                if (content.contains(stale)) {
                    offenders.add(rel + " still uses stale value " + stale);
                }
            }
        }
        assertTrue(offenders.isEmpty(), "stale config values remain: " + offenders);
        String scriptGate = read("common/src/test/java/com/gzc/just/play/last/war/common/di/UnifiedDevScriptsContractTest.java");
        assertTrue(scriptGate.contains("DB_BASENAMES = (\\\"dev.db\\\",)"),
            "UnifiedDevScriptsContractTest must lock the single dev.db name");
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
        throw new IllegalStateException("Cannot locate repo root");
    }
}
