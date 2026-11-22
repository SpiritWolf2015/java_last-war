package com.gzc.just.play.last.war.centralserver.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** PlayerInventoryJdbcRepository 的语义锁定测试（真红 V4：WHERE 条件与列序）。 */
@DisplayName("PlayerInventoryJdbcRepository：原生 JDBC WHERE 过滤与列映射")
class PlayerInventoryJdbcRepositoryTest {

    private static final String DDL = """
            CREATE TABLE player_inventory (
                inventory_id INTEGER PRIMARY KEY AUTOINCREMENT,
                player_id INTEGER NOT NULL,
                item_id INTEGER NOT NULL,
                item_name TEXT,
                item_type INTEGER,
                quantity INTEGER NOT NULL DEFAULT 0,
                is_equipped INTEGER NOT NULL DEFAULT 0,
                created_at TEXT NOT NULL,
                UNIQUE(player_id, item_id)
            )
            """;

    @TempDir
    Path tempDir;

    private DataSource dataSource;

    private PlayerInventoryJdbcRepository repository;

    @BeforeEach
    void setUp() {
        dataSource = JdbcTestSupport.newDataSource(tempDir.resolve("player-inventory.db"));
        JdbcTestSupport.createTable(dataSource, DDL);
        repository = new PlayerInventoryJdbcRepository(dataSource);
    }

    /** 真红 V4：把 SELECT_BY_PLAYER 的 WHERE 改成恒真条件，本断言 MUST FAIL。 */
    @Test
    void scenarioV4_selectByPlayerHonorsWhereClause() {
        repository.save(buildRow(100L, 11L, "sword"));
        repository.save(buildRow(100L, 12L, "shield"));
        repository.save(buildRow(200L, 13L, "potion"));

        assertEquals(2, repository.findByPlayerId(100L).size());
        assertEquals(2, repository.countByPlayerId(100L));
        assertEquals(1, repository.findByPlayerId(200L).size());
    }

    @Test
    void findByPlayerIdMapsEveryColumnInDeclaredOrder() {
        PlayerInventoryRow row = buildRow(100L, 11L, "sword");
        row.setQuantity(3);
        row.setIsEquipped(1);
        row.setItemType(4);
        row.setCreatedAt("2026-11-22T10:00:00");
        repository.save(row);

        PlayerInventoryRow loaded = repository.findByPlayerId(100L).get(0);
        assertEquals(100L, loaded.getPlayerId());
        assertEquals(11L, loaded.getItemId());
        assertEquals("sword", loaded.getItemName());
        assertEquals(4, loaded.getItemType());
        assertEquals(3, loaded.getQuantity());
        assertEquals(1, loaded.getIsEquipped());
        assertEquals("2026-11-22T10:00:00", loaded.getCreatedAt());
        assertTrue(loaded.getInventoryId() > 0);
    }

    private PlayerInventoryRow buildRow(long playerId, long itemId, String name) {
        PlayerInventoryRow row = new PlayerInventoryRow();
        row.setPlayerId(playerId);
        row.setItemId(itemId);
        row.setItemName(name);
        row.setItemType(1);
        row.setQuantity(1);
        row.setIsEquipped(0);
        row.setCreatedAt("2026-11-22T00:00:00");
        return row;
    }
}
