package com.gzc.just.play.last.war.centralserver.battle;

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
 * 引导战专属结算的源码语义锁（Scenario S28）。
 *
 * <p>真红破坏点：把结算状态读写上移到连接线程、往生产源码加 16434 发送调用、
 * 或往任一 .proto 追加字段，任一 SHALL 令 S28 FAIL。</p>
 */
@DisplayName("GuideBattleAwardContractTest：协议冻结与线程归属（S28）")
class GuideBattleAwardContractTest {

    private static final Path REPO = repoRoot();

    private static final String BATTLE =
        "central-server/src/main/java/com/gzc/just/play/last/war/centralserver/battle/";

    private static final String HANDLER =
        "central-server/src/main/java/com/gzc/just/play/last/war/centralserver/handler/";

    @Test
    @DisplayName("S28 协议冻结与线程归属 SHALL 保持")
    void s28_protocolAndThreadOwnershipShallHold() throws IOException {
        assertFalse(hasProtoDiff(), "五个 .proto SHALL 零改动");
        assertTrue(gitDiff("openspec/specs/cs-guide-battle-creation-entry/spec.md").isEmpty(),
            "cs-guide-battle-creation-entry 的 S6【待确认】SHALL NOT 被本 change 代勾");

        String settlement = read(BATTLE + "GuideBattleSettlementService.java");
        String generic = read(BATTLE + "BattleSettlementService.java");
        String command = read(HANDLER + "FinishBattleCommand.java");
        assertTrue(settlement.contains("guideStepDao.appendTask("), "进度推进 SHALL 经 dao 具名入口");
        assertTrue(settlement.contains("guideStepDao.flushChanged("), "落库 SHALL 经 dao 具名入口");
        assertTrue(generic.contains("BattleType.Guide1 == battle.getBattleType()"),
            "泛型结算入口 SHALL 按 battleType 分流");
        assertTrue(generic.contains("configureGuideSettlement"), "引导结算 SHALL 显式注入");
        assertFalse(command.contains("settleGuideBattle("), "连接线程 SHALL NOT 直接结算");
        assertFalse(command.contains("settleBattle("), "连接线程 SHALL NOT 直接结算");

        List<String> forbidden = List.of("NotifySSGuideBattleEnd", "16434",
            "eMsgToCSFromSS_AskUpdateGuideStep", "AddRunes", "SynCurGold", "SynUserLvInfo");
        for (String keyword : forbidden) {
            for (Path source : javaSources("central-server")) {
                assertFalse(readSource(source).contains(keyword),
                    "生产源码 SHALL NOT 出现零消费项 " + keyword + "：" + source);
            }
            for (Path source : javaSources("scene-server")) {
                assertFalse(readSource(source).contains(keyword),
                    "生产源码 SHALL NOT 出现零消费项 " + keyword + "：" + source);
            }
        }
    }

    private List<Path> javaSources(String module) throws IOException {
        List<Path> result = new ArrayList<>();
        Path root = REPO.resolve(module + "/src/main/java");
        if (!Files.isDirectory(root)) {
            return result;
        }
        try (var stream = Files.walk(root)) {
            stream.filter(path -> path.toString().endsWith(".java")).forEach(result::add);
        }
        return result;
    }

    private String read(String rel) throws IOException {
        return readSource(REPO.resolve(rel));
    }

    private String readSource(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private boolean hasProtoDiff() throws IOException {
        for (String line : gitDiff(null).split("\n")) {
            if (line.endsWith(".proto")) {
                return true;
            }
        }
        return false;
    }

    private String gitDiff(String pathspec) throws IOException {
        List<String> command = new ArrayList<>();
        command.add("git");
        command.add("diff");
        command.add("--name-only");
        if (pathspec != null) {
            command.add("--");
            command.add(pathspec);
        }
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(REPO.toFile());
        builder.redirectErrorStream(true);
        Process process = builder.start();
        try {
            return new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        } finally {
            process.destroy();
        }
    }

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
