package com.gzc.just.play.last.war.sceneserver.battle.world;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 跨战斗隔离契约锁（R4S1 / R4S2）：两场战斗同主键互不干扰，且无跨战斗反查入口。
 */
@DisplayName("跨战斗隔离：同主键互不干扰 / 无反查入口（R4S1 / R4S2）")
class BattleIsolationContractTest {

    private static GameUnit unit(long id) {
        GameUnit value = Mockito.mock(GameUnit.class);
        Mockito.when(value.getObjectId()).thenReturn(id);
        return value;
    }

    @Test
    @DisplayName("R4S1 两场战斗同主键实体 SHALL 互不干扰")
    void sameIdInTwoBattles_R4S1() {
        BattleDataSource first = new BattleDataSource(new UnitTable(), new PlayerBindingTable());
        BattleDataSource second = new BattleDataSource(new UnitTable(), new PlayerBindingTable());
        GameUnit firstUnit = unit(7L);
        GameUnit secondUnit = unit(7L);
        assertTrue(first.register(firstUnit));
        assertTrue(second.register(secondUnit));

        first.updateVitals(7L, 50, 30);
        assertSame(firstUnit, first.find(7L));
        assertSame(secondUnit, second.find(7L));
        Mockito.verify(firstUnit).setCurrentHealth(50);
        Mockito.verify(secondUnit, Mockito.never()).setCurrentHealth(Mockito.anyInt());

        first.clear();
        assertNull(first.find(7L));
        assertSame(secondUnit, second.find(7L), "另一场战斗的更新 SHALL NOT 可见");
    }

    @Test
    @DisplayName("R4S2 门面与表 SHALL NOT 提供跨战斗全局反查入口")
    void noCrossBattleLookup_R4S2() throws IOException {
        String datasource = readRepo("scene-server/src/main/java/com/gzc/just/play/last/war/"
            + "sceneserver/battle/world/BattleDataSource.java");
        String table = readRepo("scene-server/src/main/java/com/gzc/just/play/last/war/"
            + "sceneserver/battle/world/UnitTable.java");
        for (String source : new String[] {datasource, table}) {
            assertFalse(source.contains("static final Map"),
                "R4S2 SHALL NOT 持有静态全局表");
            assertFalse(source.contains("getBattleId()"),
                "R4S2 SHALL NOT 按战斗标识反查其它战斗实例");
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
