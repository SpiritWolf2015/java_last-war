package com.gzc.just.play.last.war.centralserver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 引导战入口的源码语义锁（Scenario S1 / S2 / S6）。
 *
 * <p>锁定「8240 只经 GS 8195 一条入口」「生产取号只在全局 actor 可达路径」
 * 「2.6 零消费项与 3.1 真机留【待确认】」三条不可回退的约束。真红破坏点：
 * 删 8240 分发分支、把 next() 上移到 handler、或顺手实现零消费项，对应用例 SHALL FAIL。</p>
 */
@DisplayName("引导战入口：路由唯一归属 / 发号收口 / 协议冻结（S1/S2/S6）")
class GuideBattleEntryContractTest {

    private static final String CENTRAL_HANDLER =
        "central-server/src/main/java/com/gzc/just/play/last/war/centralserver/handler/";

    private static final String CENTRAL_SERVICE =
        "central-server/src/main/java/com/gzc/just/play/last/war/centralserver/service/";

    private static final String CENTRAL_BOOTSTRAP =
        "central-server/src/main/java/com/gzc/just/play/last/war/centralserver/bootstrap/";

    private static final String GATE_HANDLER =
        "gate-server/src/main/java/com/gzc/just/play/last/war/gateserver/handler/";

    @Test
    @DisplayName("S1 CS 入口 SHALL 由 ReportGCMsgHandler 的 8240 分支分发，且全库无独立 @MessageHandler(8240)")
    void s1_csEntryShallDispatch8240ViaReportGCMsg() throws IOException {
        String handler = readRepo(CENTRAL_HANDLER + "ReportGCMsgHandler.java");
        assertTrue(handler.contains("MSG_ID_ASK_GUIDE_BATTLE = 8240"),
            "CS SHALL 识别 8240 这个 othermsgid（真红：删掉本分支 SHALL FAIL）");
        assertTrue(handler.contains("handleAskGuideBattle(nsid, otherMsg, ctx)"),
            "CS SHALL 有 8240 分发分支");
        assertTrue(handler.contains("commandSink.accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,"),
            "CS SHALL 只投递具名命令，SHALL NOT 直接建战");
        assertTrue(handler.contains("new GuideBattleCommand("),
            "CS SHALL 只投递具名命令，SHALL NOT 直接建战");
        assertTrue(handler.contains("return 8195"),
            "CS 外层 msgId SHALL 恒为 ReportGCMsg(8195)");

        String forwarder = readRepo(GATE_HANDLER + "CentralMessageForwarder.java");
        assertTrue(forwarder.contains("8240"), "GS SHALL 把 8240 列入转发白名单");

        Pattern independentHandler = Pattern.compile("@MessageHandler\\([^)]*8240", Pattern.DOTALL);
        for (String src : readAllJava("central-server", "gate-server")) {
            assertFalse(independentHandler.matcher(src).find(),
                "SHALL NOT 新建独立 @MessageHandler(8240)：CS 从不直接收 8240，属死代码（design D1）");
        }
    }

    @Test
    @DisplayName("S2 生产 next() SHALL 只在全局 actor 可达路径，handler SHALL NOT 直接取号（兑现 align 6.1）")
    void s2_nextShallOnlyReachGlobalActorPaths() throws IOException {
        List<String> sources = readAllJava("central-server", "gate-server");
        int nextSites = 0;
        for (String src : sources) {
            if (src.contains("battleIdGenerator.next()")) {
                nextSites++;
            }
        }
        assertTrue(nextSites >= 2, "生产取号点 SHALL 存在并收口到全局 actor 可达路径");

        String handler = readRepo(CENTRAL_HANDLER + "ReportGCMsgHandler.java");
        assertFalse(handler.contains(".next()"), "handler SHALL NOT 直接取号（真红：上移 next() SHALL FAIL）");
        assertFalse(handler.contains("BattleIdGenerator"), "handler SHALL NOT 依赖发号器");
        String forwarder = readRepo(GATE_HANDLER + "CentralMessageForwarder.java");
        assertFalse(forwarder.contains(".next()"), "GS 转发器 SHALL NOT 取号");

        String command = readRepo(CENTRAL_HANDLER + "GuideBattleCommand.java");
        assertTrue(command.contains("implements Runnable"), "建战 SHALL 封装成具名 Runnable");
        assertTrue(command.contains("guideBattleCreationService.create("),
            "命令 SHALL 单行委托建战服务");
        String bootstrap = readRepo(CENTRAL_BOOTSTRAP + "CentralRuntimeBootstrap.java");
        assertTrue(bootstrap.contains(
            "reportGcHandler.configureGuideBattle(guideBattleCreationService, commandSink)"),
            "启动壳 SHALL 把 commandSink 注入入口（真红：删掉本接线 SHALL FAIL）");

        String service = readRepo(CENTRAL_SERVICE + "GuideBattleCreationService.java");
        assertEquals(1, countOccurrences(service, "battleIdGenerator.next()"),
            "建战服务 SHALL 恰有一个取号点，且只经 GuideBattleCommand 进入 actor");
    }

    @Test
    @DisplayName("S6 协议关键字段 SHALL 保持冻结，2.6 零消费项与 3.1 真机 SHALL 留【待确认】")
    void s6_protocolShallStayFrozenAndGapsShallRemainPending() throws IOException {
        for (String src : readAllJava("central-server", "gate-server")) {
            assertFalse(src.contains("NotifySSGuideBattleEnd"),
                "16434 SHALL 留【待确认】，SHALL NOT 顺手实现（真红：加一行发送 SHALL FAIL）");
        }

        // GuideAward(302) 已由 F3 实现；判据由「全库零命中」精确化为
        // 「仅引导结算服务可组 302 消息 + SS 侧零发送」，SHALL NOT 直接删掉该判据。
        int awardBuilders = 0;
        for (String src : readAllJava("central-server")) {
            if (src.contains("GSToGC.GuideAward.newBuilder")) {
                awardBuilders++;
            }
        }
        assertEquals(1, awardBuilders, "302 SHALL 仅由引导结算服务组包（F3）");
        for (String src : readAllJava("scene-server")) {
            assertFalse(src.contains("GuideAward"), "SS 侧 SHALL NOT 发送 302（F3）");
        }

        // 8231 消费侧已由 F2 补齐；判据由「全库零命中」精确化为
        // 「SS 侧零发送 + CS 侧唯一认领者 + CS 侧无发送调用」，SHALL NOT 直接删掉该判据。
        int owners = 0;
        for (String src : readAllJava("central-server")) {
            if (src.contains("class UpGuideBattleStepHandler implements SimpleMessageHandler")) {
                owners++;
            }
            assertFalse(src.contains("SSToCS.UpGuideBattleStep.newBuilder"),
                "CS 侧 SHALL NOT 出现 8231 发送调用（F2）");
        }
        assertEquals(1, owners, "8231 消费侧 SHALL 恰好一个认领者（F2）");
        for (String src : readAllJava("scene-server")) {
            assertFalse(src.contains("UpGuideBattleStep"),
                "8231 发送侧 SHALL 留【待确认】，SHALL NOT 顺手实现");
        }

        String gcToCs = readRepo("common/src/main/proto/GCToCS.proto");
        assertTrue(gcToCs.contains("eMsgToGSToCSFromGC_AskGuideBattle = 8240"),
            "8240 协议 SHALL 保持冻结（A8）");
        String csToSs = readRepo("common/src/main/proto/CSToSS.proto");
        assertTrue(csToSs.contains("eBattleType_Guide1 = 3"));
        assertTrue(csToSs.contains("eBattleType_Guide2 = 4"));

        String design = readChangeDoc("design.md");
        assertTrue(design.contains("【待确认】"), "design SHALL 登记 2.6 / 3.1 / D4 待确认项");
        String tasks = readChangeDoc("tasks.md");
        assertTrue(tasks.contains("【待确认】"), "tasks SHALL 保留未勾选的待确认项");
    }

    /** 读取 change 文档，兼容活动目录与归档目录（归档后 change 文档冻结在 archive/ 下）。 */
    private static String readChangeDoc(String fileName) throws IOException {
        Path openspec = findRepoDir("openspec");
        if (openspec == null) {
            throw new IOException("openspec root not found");
        }
        Path active = openspec.resolve("changes/port-cs-guide-battle-creation-entry").resolve(fileName);
        if (Files.exists(active)) {
            return Files.readString(active, StandardCharsets.UTF_8);
        }
        Path archiveRoot = openspec.resolve("changes/archive");
        if (Files.isDirectory(archiveRoot)) {
            try (Stream<Path> paths = Files.list(archiveRoot)) {
                List<Path> dirs = paths.toList();
                for (Path dir : dirs) {
                    if (dir.getFileName().toString().endsWith("port-cs-guide-battle-creation-entry")) {
                        Path archived = dir.resolve(fileName);
                        if (Files.exists(archived)) {
                            return Files.readString(archived, StandardCharsets.UTF_8);
                        }
                    }
                }
            }
        }
        throw new IOException("Change doc not found (active or archived): " + fileName);
    }

    /** 读仓库内任意文本文件，兼容 surefire cwd 为项目根或模块目录两种情形。 */
    private static String readRepo(String pathFromRepoRoot) throws IOException {
        Path direct = Path.of(pathFromRepoRoot);
        if (Files.exists(direct)) {
            return Files.readString(direct, StandardCharsets.UTF_8);
        }
        Path fromModule = Path.of("..").resolve(pathFromRepoRoot);
        if (Files.exists(fromModule)) {
            return Files.readString(fromModule, StandardCharsets.UTF_8);
        }
        throw new IOException("Source not found: " + pathFromRepoRoot);
    }

    /** 收集若干模块 src/main/java 下全部 .java 源文件内容。 */
    private static List<String> readAllJava(String... modules) throws IOException {
        List<String> contents = new ArrayList<>();
        for (String module : modules) {
            Path root = findRepoDir(module + "/src/main/java");
            if (root == null) {
                continue;
            }
            try (Stream<Path> paths = Files.walk(root)) {
                List<Path> files = paths.toList();
                for (Path file : files) {
                    if (file.toString().endsWith(".java")) {
                        contents.add(Files.readString(file, StandardCharsets.UTF_8));
                    }
                }
            }
        }
        return contents;
    }

    private static Path findRepoDir(String pathFromRepoRoot) {
        Path direct = Path.of(pathFromRepoRoot);
        if (Files.isDirectory(direct)) {
            return direct;
        }
        Path fromModule = Path.of("..").resolve(pathFromRepoRoot);
        if (Files.isDirectory(fromModule)) {
            return fromModule;
        }
        return null;
    }

    private static int countOccurrences(String text, String needle) {
        int count = 0;
        int idx = 0;
        while ((idx = text.indexOf(needle, idx)) >= 0) {
            count++;
            idx += needle.length();
        }
        return count;
    }
}
