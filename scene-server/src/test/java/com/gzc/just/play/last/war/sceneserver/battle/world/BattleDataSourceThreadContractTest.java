package com.gzc.just.play.last.war.sceneserver.battle.world;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 数据源线程归属契约锁（R5S1 / R5S2）：scope=battle、owner=BattleActorRuntime，
 * 跨线程只带主键，运行态零额外同步原语。
 */
@DisplayName("数据源线程归属：跨线程只带主键 / 零额外同步原语（R5S1 / R5S2）")
class BattleDataSourceThreadContractTest {

    private static final String WORLD = "scene-server/src/main/java/com/gzc/just/play/last/war/"
        + "sceneserver/battle/world/";

    private static final String[] DATASOURCE_FILES = {
        WORLD + "BattleDataSource.java", WORLD + "UnitTable.java", WORLD + "PlayerBindingTable.java"};

    private static final String[] FORBIDDEN = {
        "synchronized", "volatile", "Atomic", "ConcurrentHashMap", "ReentrantLock"};

    @Test
    @DisplayName("R5S1 跨线程 SHALL 只带主键，数据源 SHALL NOT 提供跨战斗反查")
    void commandCarriesIdOnly_R5S1() throws IOException {
        for (String file : DATASOURCE_FILES) {
            String source = readRepo(file);
            assertFalse(source.contains("getBattleId()"),
                "R5S1 SHALL NOT 按战斗标识反查其它战斗实例: " + file);
            assertFalse(source.contains("static final Map"),
                "R5S1 SHALL NOT 持有静态全局表: " + file);
        }
        String inbox = readRepo("scene-server/src/main/java/com/gzc/just/play/last/war/"
            + "sceneserver/battle/manager/BattleInbox.java");
        assertFalse(inbox.contains("GameUnit"),
            "R5S1 command 通道 SHALL NOT 携带实体引用");
    }

    @Test
    @DisplayName("R5S2 数据源 SHALL NOT 使用锁 / volatile / 原子类 / 并发容器")
    void noSyncPrimitives_R5S2() throws IOException {
        for (String file : DATASOURCE_FILES) {
            String source = readRepo(file);
            for (String forbidden : FORBIDDEN) {
                assertFalse(source.contains(forbidden),
                    "R5S2 SHALL NOT 出现 " + forbidden + ": " + file);
            }
        }
        String allowlist = readRepo("scripts/ci/thread_ownership_allowlist.txt");
        assertTrue(allowlist.contains("scene-server"), "R5S2 门禁基线 SHALL 仍覆盖 scene-server 作用域");
        for (String file : DATASOURCE_FILES) {
            assertFalse(allowlist.contains(file.replace("scene-server/", "")),
                "R5S2 数据源 SHALL NOT 登记到并发保护基线: " + file);
        }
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
}
