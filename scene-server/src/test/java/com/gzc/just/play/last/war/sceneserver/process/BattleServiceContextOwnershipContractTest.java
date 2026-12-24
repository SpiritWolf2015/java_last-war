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
 * 进程级战斗 service 上下文归属的源码语义锁。
 *
 * <p>本子阶段只锁定 S2（解析链死代码退场）；S1 / S3 分别在子阶段 C2 / C3 补齐。
 */
@DisplayName("BattleService 上下文归属：源码语义锁")
class BattleServiceContextOwnershipContractTest {

    private static final String PARSER =
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/util/BattleMessageParser.java";

    @Test
    @DisplayName("S2 仅测试存活的解析链死代码 SHALL 删除且解析器不持有进程级管理器")
    void s2_deadParserChainShallBeRemoved() throws IOException {
        String parser = readRepo(PARSER);
        assertFalse(parser.contains("battleIdResolvers"),
            "battleIdResolvers 表 SHALL 已删除（真红：恢复该字段 SHALL FAIL）");
        assertFalse(parser.contains("extractBattleIdFromMessage"),
            "extractBattleIdFromMessage SHALL 已删除");
        assertFalse(parser.contains("resolveBattleIdByUser"),
            "resolveBattleIdByUser SHALL 已删除（真红：恢复该方法 SHALL FAIL）");
        assertFalse(parser.contains("EnhancedBattleSessionManager"),
            "解析器 SHALL NOT 持有进程级会话管理器");
        assertFalse(repoFileExists("scene-server/src/main/java/com/gzc/just/play/last/war/"
            + "sceneserver/util/UserBattleIdResolver.java"),
            "UserBattleIdResolver SHALL 已删除");
        assertFalse(repoFileExists("scene-server/src/main/java/com/gzc/just/play/last/war/"
            + "sceneserver/util/CreateBattleBattleIdResolver.java"),
            "CreateBattleBattleIdResolver SHALL 已删除");
        assertTrue(parser.contains("userIdResolvers"), "userIdResolvers 活跃解析链 SHALL 保留");
    }

    /** 读仓库内文本文件，兼容 surefire cwd 为项目根或模块目录两种情形。 */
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
