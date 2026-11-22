package com.gzc.just.play.last.war.centralserver.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** GameConfigJdbcRepository 的语义锁定测试（真红 V4）。 */
@DisplayName("GameConfigJdbcRepository：原生 JDBC CRUD 与列映射")
class GameConfigJdbcRepositoryTest {

    private static final String DDL = """
            CREATE TABLE game_configs (
                config_id INTEGER PRIMARY KEY AUTOINCREMENT,
                config_key TEXT NOT NULL UNIQUE,
                config_value TEXT NOT NULL,
                config_type TEXT,
                config_group TEXT
            )
            """;

    @TempDir
    Path tempDir;

    private DataSource dataSource;

    private GameConfigJdbcRepository repository;

    @BeforeEach
    void setUp() {
        dataSource = JdbcTestSupport.newDataSource(tempDir.resolve("game-configs.db"));
        JdbcTestSupport.createTable(dataSource, DDL);
        repository = new GameConfigJdbcRepository(dataSource);
    }

    @Test
    void saveAndFindByKeyKeepsEveryColumnInOrder() {
        GameConfigRow row = new GameConfigRow();
        row.setConfigKey("battle.timeout");
        row.setConfigValue("90");
        row.setConfigType("INT");
        row.setConfigGroup("battle");

        GameConfigRow saved = repository.save(row);

        assertTrue(saved.getConfigId() > 0);
        GameConfigRow loaded = repository.findByKey("battle.timeout").orElseThrow();
        assertEquals("battle.timeout", loaded.getConfigKey());
        assertEquals("90", loaded.getConfigValue());
        assertEquals("INT", loaded.getConfigType());
        assertEquals("battle", loaded.getConfigGroup());
    }

    @Test
    void findByKeyMissesAndDeleteByKeyRemovesOnlyTargetRow() {
        GameConfigRow first = new GameConfigRow();
        first.setConfigKey("keep.key");
        first.setConfigValue("v1");
        first.setConfigType("STRING");
        first.setConfigGroup("g1");
        repository.save(first);

        GameConfigRow second = new GameConfigRow();
        second.setConfigKey("drop.key");
        second.setConfigValue("v2");
        second.setConfigType("STRING");
        second.setConfigGroup("g2");
        repository.save(second);

        assertFalse(repository.findByKey("absent.key").isPresent());
        assertTrue(repository.deleteByKey("drop.key"));
        assertFalse(repository.findByKey("drop.key").isPresent());
        assertEquals("v1", repository.findByKey("keep.key").orElseThrow().getConfigValue());
    }
}
