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
 * 登录期教学进度的源码语义锁（Scenario S11 / S12）。
 *
 * <p>真红破坏点：把 {@code GuideStepDao} 读写上移到 {@code ReportGCMsgHandler.handleAskLogin}
 * SHALL 令 S11 FAIL；往任一生产源码加 16434 发送调用或往任一 .proto 追加字段 SHALL 令 S12 FAIL。</p>
 */
@DisplayName("GuideLoginContractTest：线程归属与协议冻结（S11/S12）")
class GuideLoginContractTest {

    private static final Path MAIN = Paths.get("src", "main", "java", "com", "gzc", "just", "play",
        "last", "war", "centralserver");

    private static final Path SCENE_MAIN = Paths.get("..", "scene-server", "src", "main", "java");

    @Test
    @DisplayName("S11 进度状态读写 SHALL 落在全局 actor 可达路径")
    void s11_stateAccessShallReachGlobalActorOnly() throws IOException {
        String handler = read(MAIN.resolve(Paths.get("handler", "ReportGCMsgHandler.java")));
        String command = read(MAIN.resolve(Paths.get("handler", "GuideLoginCommand.java")));
        String service = read(MAIN.resolve(Paths.get("service", "GuideLoginService.java")));

        assertFalse(handler.contains("guideStepDao"), "handler SHALL NOT 持有教学进度仓储");
        assertFalse(handler.contains("loadSteps("), "连接线程 SHALL NOT 直接读写进度状态");
        assertFalse(handler.contains("appendTask("), "连接线程 SHALL NOT 直接读写进度状态");
        assertFalse(handler.contains("flushChanged("), "连接线程 SHALL NOT 直接读写进度状态");
        assertFalse(handler.contains("postCurrentGuideSteps("), "下发 SHALL NOT 在连接线程执行");
        assertTrue(handler.contains("commandSink.accept(ThreadDispatchRoute.TCP_SESSION_TO_PROCESS,"),
            "登录分支 SHALL 经具名命令投递全局 actor");
        assertTrue(handler.contains("new GuideLoginCommand("),
            "登录分支 SHALL 经具名命令投递全局 actor");
        assertTrue(command.contains("postCurrentGuideSteps("), "命令体 SHALL 承接下发");
        assertTrue(service.contains("guideStepDao.loadSteps("), "进度加载 SHALL 落在 service 内");
    }

    @Test
    @DisplayName("S12 协议冻结与零消费缺口 SHALL 留待确认")
    void s12_protocolShallStayFrozenAndGapsShallRemainPending() throws IOException {
        assertFalse(hasProtoDiff(), "五个 .proto SHALL 零改动");
        assertTrue(gitDiff("openspec/specs/cs-guide-battle-creation-entry/spec.md").isEmpty(),
            "cs-guide-battle-creation-entry 的 S6【待确认】SHALL NOT 被本 change 代勾");

        List<String> forbidden = List.of("NotifySSGuideBattleEnd", "16434");
        for (String keyword : forbidden) {
            for (Path source : javaSources(MAIN)) {
                assertFalse(read(source).contains(keyword),
                    "生产源码 SHALL NOT 出现零消费协议 " + keyword + "：" + source);
            }
            for (Path source : javaSources(SCENE_MAIN)) {
                assertFalse(read(source).contains(keyword),
                    "生产源码 SHALL NOT 出现零消费协议 " + keyword + "：" + source);
            }
        }

        // GuideAward(302) 已由 F3 实现；判据由「全库零命中」精确化为
        // 「仅引导结算服务可组 302 消息 + SS 侧零发送」，SHALL NOT 直接删掉该判据。
        int awardBuilders = 0;
        for (Path source : javaSources(MAIN)) {
            if (read(source).contains("GSToGC.GuideAward.newBuilder")) {
                awardBuilders++;
            }
        }
        assertEquals(1, awardBuilders, "302 SHALL 仅由引导结算服务组包（F3）");
        for (Path source : javaSources(SCENE_MAIN)) {
            assertFalse(read(source).contains("GuideAward"),
                "SS 侧 SHALL NOT 发送 302（F3）：" + source);
        }

        // 8231 消费侧已由 F2 补齐；判据由「全库零命中」精确化为
        // 「SS 侧零发送 + CS 侧唯一认领者 + CS 侧无发送调用」，SHALL NOT 直接删掉该判据。
        int owners = 0;
        for (Path source : javaSources(MAIN)) {
            String src = read(source);
            if (src.contains("class UpGuideBattleStepHandler implements SimpleMessageHandler")) {
                owners++;
            }
            assertFalse(src.contains("SSToCS.UpGuideBattleStep.newBuilder"),
                "CS 侧 SHALL NOT 出现 8231 发送调用（F2）");
        }
        assertEquals(1, owners, "8231 消费侧 SHALL 恰好一个认领者（F2）");
        for (Path source : javaSources(SCENE_MAIN)) {
            assertFalse(read(source).contains("UpGuideBattleStep"),
                "8231 发送侧 SHALL 留【待确认】：" + source);
        }

        String handler = read(MAIN.resolve(Paths.get("handler", "ReportGCMsgHandler.java")));
        assertTrue(handler.contains("return 8195;"), "CS 外层 msgId SHALL 保持唯一 8195 认领者");
        assertFalse(handler.contains("@MessageHandler(name = \"GuideBattleHandler\""),
            "SHALL NOT 新建第二个引导战入口认领者");
    }

    private List<Path> javaSources(Path root) throws IOException {
        List<Path> result = new ArrayList<>();
        if (!Files.isDirectory(root)) {
            return result;
        }
        try (var stream = Files.walk(root)) {
            stream.filter(path -> path.toString().endsWith(".java")).forEach(result::add);
        }
        return result;
    }

    private String read(Path path) throws IOException {
        return Files.readString(path, StandardCharsets.UTF_8);
    }

    private boolean hasProtoDiff() throws IOException {
        for (String line : gitDiff().split("\n")) {
            if (line.endsWith(".proto")) {
                return true;
            }
        }
        return false;
    }

    private String gitDiff() throws IOException {
        return rawGitDiff(null);
    }

    private String gitDiff(String pathspec) throws IOException {
        return rawGitDiff(pathspec);
    }

    private String rawGitDiff(String pathspec) throws IOException {
        List<String> command = new ArrayList<>();
        command.add("git");
        command.add("diff");
        command.add("--name-only");
        if (pathspec != null) {
            command.add("--");
            command.add(pathspec);
        }
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.redirectErrorStream(true);
        Process process = builder.start();
        try {
            return new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        } finally {
            process.destroy();
        }
    }
}
