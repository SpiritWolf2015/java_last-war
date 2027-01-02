package com.gzc.just.play.last.war.centralserver;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
 * 引导战结束回大厅链路的源码语义锁（Scenario S33 / S34 / S35 / S36）。
 *
 * <p>真红破坏点：往任一 .proto 追加字段、往 SS 侧加 8226 发送调用、
 * 写成 {@code new GuideKillNotifyService}、往生产源码加 16434 发送调用，
 * 任一 SHALL 令对应判据 FAIL。</p>
 */
@DisplayName("GuideGoHallContractTest：协议冻结、唯一认领者与线程归属（S33-S36）")
class GuideGoHallContractTest {

    private static final Path REPO = repoRoot();

    private static final String CS_MAIN = "central-server/src/main/java/com/gzc/just/play/last/war/centralserver/";

    private static final String SS_SYSTEM =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/";

    @Test
    @DisplayName("S33/S34 线格式数值 SHALL 对齐 C++ 且协议 SHALL 冻结")
    void s33_s34_wireFormatShallMatchCppAndProtoShallStayFrozen() throws IOException {
        assertFalse(hasProtoDiff(), "五个 .proto SHALL 零改动");

        String consts = read(CS_MAIN + "service/GuideProgressConsts.java");
        assertTrue(consts.contains("BATTLE_STATE_FINISH_VALUE = 5"),
            "finish SHALL 取 C++ / Unity 线格式数值 5");
        assertTrue(consts.contains("BATTLE_STATE_WAITING_VALUE = 1"),
            "waiting SHALL 取 C++ / Unity 线格式数值 1");

        String service = read(CS_MAIN + "service/AskUserGoHallService.java");
        assertTrue(service.contains("GuideProgressConsts.BATTLE_STATE_FINISH_VALUE"),
            "8226 消费侧 SHALL 用 C++ 数值常量");
        assertTrue(service.contains("GuideProgressConsts.BATTLE_STATE_WAITING_VALUE"),
            "8226 消费侧 SHALL 用 C++ 数值常量");
        assertFalse(service.contains("BattleState.finish_VALUE"),
            "Java proto 的 finish_VALUE=4 SHALL NOT 用于 8226 消费侧");

        String broadcast =
            read("scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/process/BattleService.java");
        assertTrue(broadcast.contains("setState(processBattleStateQueryDao.queryCode(state))"),
            "Java 既有 BattleStateChange 广播口径 SHALL 保持不变");
    }

    @Test
    @DisplayName("S35 战斗内 service SHALL 由编译期图构造且 onDead 为单行委托")
    void s35_serviceShallBeGraphConstructedAndListenerShallOnlyDelegate() throws IOException {
        String service = read(SS_SYSTEM + "GuideKillNotifyService.java");
        assertTrue(service.contains("@BattleScope"), "301 service SHALL 声明 @BattleScope");
        assertTrue(service.contains("implements InBattleService"), "301 service SHALL 声明恰好一个契约");
        assertTrue(service.contains("@Inject"), "301 service SHALL 经 @Inject 构造器注入");

        for (Path source : javaSources("scene-server")) {
            assertFalse(readSource(source).contains("new GuideKillNotifyService"),
                "战斗内层次实例 SHALL NOT 由 new 产生：" + source);
        }
        for (Path source : javaSources("central-server")) {
            assertFalse(readSource(source).contains("new GuideKillNotifyService"),
                "战斗内层次实例 SHALL NOT 由 new 产生：" + source);
        }

        String bridge = read(SS_SYSTEM + "BattleUnitEventBridgeService.java");
        assertTrue(bridge.contains("GuideKillNotifyService guideKillNotify"),
            "桥接服务 SHALL 经 @Inject 构造器持有 301 service");

        String listener = read(SS_SYSTEM + "UnitBroadcastListener.java");
        assertTrue(listener.contains("owner.guideKillNotify.onUnitDead(unit, killer);"),
            "onDead SHALL 单行委托到 301 service");
        assertFalse(listener.contains("GuideKillsInfo"),
            "listener SHALL NOT 自行组 301 包或写条件分支");
    }

    @Test
    @DisplayName("S36 8226 SHALL 唯一认领且零死代码")
    void s36_goHallShallHaveSingleOwnerAndNoDeadProtocol() throws IOException {
        int owners = 0;
        for (Path source : javaSources("central-server")) {
            String src = readSource(source);
            if (src.contains("@MessageHandler") && src.contains("eMsgToCSFromSS_AskUserGoHall_VALUE")) {
                owners++;
            }
        }
        assertEquals(1, owners, "8226 消费侧 SHALL 恰好一个认领者");

        List<String> forbidden = List.of("SSToCS.AskUserGoHall.newBuilder", "NotifySSGuideBattleEnd",
            "16434", "eMsgToCSFromSS_AskUpdateGuideStep", "GuideJumpToHall");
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
