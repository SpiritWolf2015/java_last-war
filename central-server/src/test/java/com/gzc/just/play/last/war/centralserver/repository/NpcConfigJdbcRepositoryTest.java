package com.gzc.just.play.last.war.centralserver.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** NpcConfigJdbcRepository 的语义锁定测试（真红 V4：ResultSet 列序）。 */
@DisplayName("NpcConfigJdbcRepository：原生 JDBC 多列映射")
class NpcConfigJdbcRepositoryTest {

    private static final String DDL = """
            CREATE TABLE npc_configs (
                npc_id INTEGER PRIMARY KEY AUTOINCREMENT,
                npc_name TEXT NOT NULL,
                npc_type INTEGER NOT NULL,
                level INTEGER NOT NULL DEFAULT 1,
                health INTEGER NOT NULL DEFAULT 0,
                attack INTEGER NOT NULL DEFAULT 0,
                defense INTEGER NOT NULL DEFAULT 0,
                behavior_type INTEGER NOT NULL DEFAULT 0,
                ai_config TEXT
            )
            """;

    @TempDir
    Path tempDir;

    private DataSource dataSource;

    private NpcConfigJdbcRepository repository;

    @BeforeEach
    void setUp() {
        dataSource = JdbcTestSupport.newDataSource(tempDir.resolve("npc-configs.db"));
        JdbcTestSupport.createTable(dataSource, DDL);
        repository = new NpcConfigJdbcRepository(dataSource);
    }

    /** 真红 V4：把 mapRow 里 health 读成 attack 列，本断言 MUST FAIL。 */
    @Test
    void findByIdMapsEveryColumnInDeclaredOrder() {
        NpcConfigRow row = new NpcConfigRow();
        row.setNpcName("wolf");
        row.setNpcType(1);
        row.setLevel(7);
        row.setHealth(500);
        row.setAttack(80);
        row.setDefense(30);
        row.setBehaviorType(2);
        row.setAiConfig("aggressive");

        NpcConfigRow saved = repository.save(row);

        assertTrue(saved.getNpcId() > 0);
        NpcConfigRow loaded = repository.findById(saved.getNpcId()).orElseThrow();
        assertEquals("wolf", loaded.getNpcName());
        assertEquals(1, loaded.getNpcType());
        assertEquals(7, loaded.getLevel());
        assertEquals(500, loaded.getHealth());
        assertEquals(80, loaded.getAttack());
        assertEquals(30, loaded.getDefense());
        assertEquals(2, loaded.getBehaviorType());
        assertEquals("aggressive", loaded.getAiConfig());
    }

    @Test
    void findByTypeReturnsOnlyMatchingRows() {
        repository.save(buildNpc("wolf_a", 1));
        repository.save(buildNpc("wolf_b", 1));
        repository.save(buildNpc("slime", 2));

        assertEquals(2, repository.findByType(1).size());
        assertEquals(1, repository.findByType(2).size());
        assertTrue(repository.findByType(3).isEmpty());
    }

    private NpcConfigRow buildNpc(String name, int type) {
        NpcConfigRow row = new NpcConfigRow();
        row.setNpcName(name);
        row.setNpcType(type);
        row.setLevel(1);
        row.setHealth(100);
        row.setAttack(10);
        row.setDefense(5);
        row.setBehaviorType(0);
        row.setAiConfig("default");
        return row;
    }
}
