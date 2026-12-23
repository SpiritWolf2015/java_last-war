package com.gzc.just.play.last.war.sceneserver.process;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 入站编排全局 actor 命令化的源码语义锁。
 *
 * <p>三个 Scenario 各锁一处可判定的生产形态，真红点见各断言说明。
 */
@DisplayName("Scene 入站编排：全局 actor 命令化语义锁")
class SceneInboundGlobalActorDispatchContractTest {

    private static final String PROCESS = "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/process/";
    private static final String SERVICE = "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/service/";
    private static final String HANDLER = "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/handler/";

    @Test
    @DisplayName("S1 CreateBattle 链 SHALL 由具名命令在全局 actor 线程内整体执行")
    void s1_createBattleChainShallRunInGlobalActor() throws IOException {
        String service = readRepo(SERVICE + "BattleMessageService.java");
        String command = readRepo(PROCESS + "CreateBattleCommand.java");
        assertTrue(service.contains("new CreateBattleCommand(this,"),
            "handleCreateBattle SHALL 只投递命令（真红：改回就地装配 SHALL FAIL）");
        assertTrue(service.contains("public boolean handleCreateBattleInOwnerThread("),
            "装配链 SHALL 有 owner 线程入口（真红：删掉该方法 SHALL FAIL）");
        assertTrue(command.contains("sink.handleCreateBattleInOwnerThread("),
            "命令体 SHALL 直接调业务方法（真红：改回经命令通道绕行 SHALL FAIL）");
    }

    @Test
    @DisplayName("S2 GC 入站路由 SHALL 由具名命令执行且 handler 零注册表读点")
    void s2_inboundRoutingShallRunInGlobalActor() throws IOException {
        String manager = readRepo(PROCESS + "EnhancedBattleSessionManager.java");
        String handler = readRepo(HANDLER + "ReportGCMsgHandler.java");
        assertTrue(manager.contains("new RouteInboundBattleMessageCommand("),
            "入站窄入口 SHALL 只投递命令（真红：改回就地查表与投递 SHALL FAIL）");
        assertTrue(manager.contains("private void logInboundReject("),
            "失败诊断 SHALL 在 owner 线程记录（真红：删掉该方法 SHALL FAIL）");
        assertFalse(handler.contains("getTotalBattleCount()"),
            "handler SHALL NOT 就地读注册表（真红：恢复读点 SHALL FAIL）");
        assertFalse(handler.contains("getUserBattleInfo("),
            "handler SHALL NOT 就地读注册表（真红：恢复读点 SHALL FAIL）");
    }

    @Test
    @DisplayName("S3 全局命令 SHALL 只依赖进程级窄接口")
    void s3_commandsShallDependOnlyOnNarrowSinks() throws IOException {
        String[] commands = {"CreateBattleCommand.java", "RouteInboundBattleMessageCommand.java",
            "ClearBattleMappingsCommand.java"};
        for (String name : commands) {
            String source = readRepo(PROCESS + name);
            assertFalse(source.contains("EnhancedBattleSessionManager"),
                name + " SHALL NOT 依赖 ProcessService 实现类（真红：改回字段类型 SHALL FAIL）");
            assertFalse(source.contains("BattleMessageService"),
                name + " SHALL NOT 依赖 ProcessService 实现类（真红：改回字段类型 SHALL FAIL）");
        }
        assertTrue(repoFileExists("scene-server/src/test/java/com/gzc/just/play/last/war/"
            + "sceneserver/process/ImmediateGlobalActorCommandSink.java"),
            "同步执行夹具 SHALL 只存在于 src/test");
        assertTrue(readRepo("scripts/ci/cross_thread_dispatch_allowlist.txt")
                .contains("EnhancedBattleSessionManager.java|cross-thread|1|"),
            "EnhancedBattleSessionManager 的投递计数 SHALL 保持 1");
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

    /** 判断仓库内文件是否存在，兼容 surefire cwd 为项目根或模块目录两种情形。 */
    private static boolean repoFileExists(String pathFromRepoRoot) {
        return Files.exists(Path.of(pathFromRepoRoot))
            || Files.exists(Path.of("..").resolve(pathFromRepoRoot));
    }
}
