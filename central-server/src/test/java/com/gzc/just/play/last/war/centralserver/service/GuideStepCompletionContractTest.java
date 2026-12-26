package com.gzc.just.play.last.war.centralserver.service;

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
 * 引导步骤完成链路的源码语义锁（Scenario S13 / S19 / S20）。
 *
 * <p>真红破坏点：删 GS 白名单 / GS 反序列化器 / CS 8242 分发分支任一 SHALL 令 S13 FAIL；
 * 把进度读写上移到连接线程 SHALL 令 S19 FAIL；往生产源码加 16434 发送调用、
 * 往 SS 侧加 8231 发送调用或往任一 .proto 追加字段 SHALL 令 S20 FAIL。</p>
 */
@DisplayName("GuideStepCompletionContractTest：转发 / 线程归属 / 协议冻结（S13/S19/S20）")
class GuideStepCompletionContractTest {

    private static final Path REPO = repoRoot();

    private static final String CENTRAL_HANDLER =
        "central-server/src/main/java/com/gzc/just/play/last/war/centralserver/handler/";

    private static final String CENTRAL_SERVICE =
        "central-server/src/main/java/com/gzc/just/play/last/war/centralserver/service/";

    @Test
    @DisplayName("S13 8242 转发链 SHALL 完整就绪且无独立认领者")
    void s13_forwardingChainShallBeReady() throws IOException {
        String forwarder = read("gate-server/src/main/java/com/gzc/just/play/last/war/"
            + "gateserver/handler/CentralMessageForwarder.java");
        String deserializer = read("gate-server/src/main/java/com/gzc/just/play/last/war/"
            + "gateserver/config/GateServerDeserializerConfig.java");
        String handler = read(CENTRAL_HANDLER + "ReportGCMsgHandler.java");

        assertTrue(forwarder.contains("8242"), "@GcForward.msgIds SHALL 含 8242");
        assertTrue(deserializer.contains("eMsgToGSToCSFromGC_CompCSGuideStepId_VALUE"),
            "GS SHALL 登记 8242 反序列化器");
        assertTrue(handler.contains("MSG_ID_COMP_CS_GUIDE_STEP"),
            "CS SHALL 按 othermsgid=8242 分发");
        assertFalse(handler.contains("@MessageHandler(name = \"GuideStepCompHandler\""),
            "SHALL NOT 新建独立 8242 认领者");
        for (Path source : javaSources("central-server")) {
            String src = readSource(source);
            if (src.contains("@MessageHandler")) {
                assertFalse(src.contains("return 8242;"),
                    "SHALL NOT 存在独立 @MessageHandler(8242)：" + source);
            }
        }
    }

    @Test
    @DisplayName("S19 状态访问 SHALL 落在全局 actor 可达路径")
    void s19_stateAccessShallReachGlobalActorOnly() throws IOException {
        String reportHandler = read(CENTRAL_HANDLER + "ReportGCMsgHandler.java");
        String ssHandler = read(CENTRAL_HANDLER + "UpGuideBattleStepHandler.java");
        String compCommand = read(CENTRAL_HANDLER + "GuideStepCompCommand.java");
        String flushCommand = read(CENTRAL_HANDLER + "UpGuideBattleStepCommand.java");
        String service = read(CENTRAL_SERVICE + "GuideStepCompService.java");

        assertFalse(reportHandler.contains("appendTask("), "连接线程 SHALL NOT 直接写进度状态");
        assertFalse(reportHandler.contains("flushChanged("), "连接线程 SHALL NOT 直接落库");
        assertFalse(ssHandler.contains("flushChanged("), "handler SHALL NOT 直接落库");
        assertTrue(reportHandler.contains("commandSink.accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,"),
            "8242 SHALL 经具名命令投递全局 actor");
        assertTrue(reportHandler.contains("new GuideStepCompCommand("),
            "8242 SHALL 经具名命令投递全局 actor");
        assertTrue(ssHandler.contains("commandSink.accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,"),
            "8231 SHALL 经具名命令投递全局 actor");
        assertTrue(ssHandler.contains("new UpGuideBattleStepCommand("),
            "8231 SHALL 经具名命令投递全局 actor");
        assertTrue(compCommand.contains("completeStep("), "命令体 SHALL 承接步骤完成");
        assertTrue(flushCommand.contains("flushChanged("), "命令体 SHALL 承接落库");
        assertTrue(service.contains("guideStepDao.appendTask("), "追加 SHALL 落在 service 内");
    }

    @Test
    @DisplayName("S20 协议冻结与零消费缺口 SHALL 留待确认")
    void s20_protocolShallStayFrozenAndGapsShallRemainPending() throws IOException {
        assertFalse(hasProtoDiff(), "五个 .proto SHALL 零改动");
        assertTrue(gitDiff("openspec/specs/cs-guide-battle-creation-entry/spec.md").isEmpty(),
            "cs-guide-battle-creation-entry 的 S6【待确认】SHALL NOT 被本 change 代勾");

        List<String> forbidden = List.of("NotifySSGuideBattleEnd", "16434",
            "eMsgToCSFromSS_AskUpdateGuideStep");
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

        // GuideAward(302) 已由 F3 实现；判据由「全库零命中」精确化为
        // 「仅引导结算服务可组 302 消息 + SS 侧零发送」，SHALL NOT 直接删掉该判据。
        int awardBuilders = 0;
        for (Path source : javaSources("central-server")) {
            if (readSource(source).contains("GSToGC.GuideAward.newBuilder")) {
                awardBuilders++;
            }
        }
        assertEquals(1, awardBuilders, "302 SHALL 仅由引导结算服务组包（F3）");
        for (Path source : javaSources("scene-server")) {
            assertFalse(readSource(source).contains("GuideAward"),
                "SS 侧 SHALL NOT 发送 302（F3）：" + source);
        }

        for (Path source : javaSources("scene-server")) {
            assertFalse(readSource(source).contains("UpGuideBattleStep"),
                "8231 发送侧 SHALL 留【待确认】：" + source);
        }
        String handler = read(CENTRAL_HANDLER + "ReportGCMsgHandler.java");
        assertTrue(handler.contains("return 8195;"), "CS 外层 msgId SHALL 保持唯一 8195 认领者");
        assertEquals(1, countFilesContaining("central-server",
            "class UpGuideBattleStepHandler implements SimpleMessageHandler"),
            "8231 消费侧 SHALL 恰好一个认领者");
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

    private int countFilesContaining(String module, String needle) throws IOException {
        int count = 0;
        for (Path source : javaSources(module)) {
            if (readSource(source).contains(needle)) {
                count++;
            }
        }
        return count;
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
