package com.gzc.just.play.last.war.centralserver.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.centralserver.user.model.UserStatus;
import com.gzc.just.play.last.war.common.compat.JdbcTemplate;

@DisplayName("JdbcStatusRepository：all-in-one 持久化与旧库兼容")
class JdbcStatusRepositoryTest {

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("save：应持久化 battle 累计统计字段")
    void saveShouldPersistBattleAggregateFields() {
        JdbcStatusRepository repository = createRepository(tempDir.resolve("battle-stats.db"));

        User user = buildUser("battle_user");
        user.setWinCount(3);
        user.setLoseCount(1);
        user.setTotalBattleCount(4);
        user.setTotalKills(12);
        user.setTotalDeaths(5);
        user.setTotalAssists(7);
        user.setTotalDestroyBuildings(2);
        user.setTotalLastHits(18);
        user.setTotalDiamondUsed(6L);
        user.setTotalGoldUsed(320L);

        repository.save(user);

        user.setTotalBattleCount(5);
        user.setTotalKills(15);
        user.setTotalDeaths(6);
        user.setTotalAssists(9);
        user.setTotalDestroyBuildings(3);
        user.setTotalLastHits(21);
        user.setTotalDiamondUsed(8L);
        user.setTotalGoldUsed(410L);
        repository.save(user);

        User persisted = repository.findById(user.getUserId()).orElseThrow();
        assertEquals(5, persisted.getTotalBattleCount());
        assertEquals(15, persisted.getTotalKills());
        assertEquals(6, persisted.getTotalDeaths());
        assertEquals(9, persisted.getTotalAssists());
        assertEquals(3, persisted.getTotalDestroyBuildings());
        assertEquals(21, persisted.getTotalLastHits());
        assertEquals(8L, persisted.getTotalDiamondUsed());
        assertEquals(410L, persisted.getTotalGoldUsed());
    }

    @Test
    @DisplayName("init：应给旧 players 表补齐 battle 累计统计列")
    void initShouldAddMissingBattleAggregateColumnsToLegacyPlayersTable() {
        SQLiteDataSource dataSource = createDataSource(tempDir.resolve("legacy-schema.db"));
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        jdbcTemplate.execute("""
                CREATE TABLE players (
                    player_id INTEGER PRIMARY KEY AUTOINCREMENT,
                    username TEXT NOT NULL UNIQUE,
                    password_hash TEXT NOT NULL DEFAULT 'default_hash',
                    salt TEXT NOT NULL DEFAULT 'default_salt',
                    nickname TEXT,
                    head_id INTEGER DEFAULT 1,
                    gender INTEGER DEFAULT 1,
                    level INTEGER NOT NULL DEFAULT 1,
                    experience INTEGER NOT NULL DEFAULT 0,
                    gold INTEGER NOT NULL DEFAULT 0,
                    diamond INTEGER NOT NULL DEFAULT 0,
                    gems INTEGER NOT NULL DEFAULT 0,
                    power INTEGER NOT NULL DEFAULT 100,
                    max_power INTEGER NOT NULL DEFAULT 100,
                    last_power_recover_time TEXT,
                    guild_id INTEGER,
                    main_character_id INTEGER,
                    battle_power INTEGER NOT NULL DEFAULT 0,
                    win_count INTEGER NOT NULL DEFAULT 0,
                    lose_count INTEGER NOT NULL DEFAULT 0,
                    rank_score INTEGER NOT NULL DEFAULT 0,
                    rank_tier INTEGER NOT NULL DEFAULT 0,
                    status TEXT NOT NULL DEFAULT 'OFFLINE',
                    last_login_time TEXT,
                    last_logout_time TEXT,
                    create_time TEXT NOT NULL,
                    update_time TEXT,
                    is_vip INTEGER NOT NULL DEFAULT 0,
                    vip_level INTEGER NOT NULL DEFAULT 0,
                    vip_expire_time TEXT,
                    remarks TEXT,
                    is_online INTEGER NOT NULL DEFAULT 0
                )
            """);

        JdbcStatusRepository repository = new JdbcStatusRepository(dataSource);
        repository.init();

        List<Map<String, Object>> columns = jdbcTemplate.queryForList("PRAGMA table_info('players')");
        assertTrue(hasColumn(columns, "total_battle_count"));
        assertTrue(hasColumn(columns, "total_kills"));
        assertTrue(hasColumn(columns, "total_deaths"));
        assertTrue(hasColumn(columns, "total_assists"));
        assertTrue(hasColumn(columns, "total_destroy_buildings"));
        assertTrue(hasColumn(columns, "total_last_hits"));
        assertTrue(hasColumn(columns, "total_diamond_used"));
        assertTrue(hasColumn(columns, "total_gold_used"));
    }

    @Test
    @DisplayName("查询 / 存在性 / 删除 / 昵称列表")
    void shouldRunQueryAndDeleteApis() {
        JdbcStatusRepository repository = createRepository(tempDir.resolve("crud.db"));
        User user = buildUser("crud_user");
        repository.save(user);

        assertTrue(repository.findById(user.getUserId()).isPresent());
        assertTrue(repository.findByUsername("crud_user").isPresent());
        assertTrue(repository.existsById(user.getUserId()));
        assertFalse(repository.existsById(999999L));
        assertTrue(repository.findAllNicknames().contains("nick-crud_user"));

        repository.deleteById(user.getUserId());
        assertFalse(repository.existsById(user.getUserId()));
    }

    @Test
    @DisplayName("init：重复执行幂等")
    void initShouldBeIdempotent() {
        JdbcStatusRepository repository = createRepository(tempDir.resolve("idempotent.db"));
        repository.init();
        repository.init();
    }

    @Test
    @DisplayName("init：旧 password 字段走重建表迁移")
    void initShouldMigrateLegacyPasswordField() {
        SQLiteDataSource dataSource = createDataSource(tempDir.resolve("legacy-password.db"));
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        jdbcTemplate.execute("CREATE TABLE players (player_id INTEGER PRIMARY KEY, username TEXT NOT NULL UNIQUE, "
            + "password TEXT NOT NULL, create_time TEXT NOT NULL)");

        JdbcStatusRepository repository = new JdbcStatusRepository(dataSource);
        repository.init();

        List<Map<String, Object>> columns = jdbcTemplate.queryForList("PRAGMA table_info('players')");
        assertFalse(hasColumn(columns, "password"));
        assertTrue(hasColumn(columns, "password_hash"));
    }

    @Test
    @DisplayName("init：旧 id 列触发表重建与迁移 SQL 构造")
    void initShouldRebuildLegacyIdTable() {
        SQLiteDataSource dataSource = createDataSource(tempDir.resolve("legacy-id.db"));
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        jdbcTemplate.execute("CREATE TABLE players (id INTEGER PRIMARY KEY, username TEXT NOT NULL UNIQUE, "
            + "status TEXT NOT NULL DEFAULT 'OFFLINE', rank_score INTEGER, create_time TEXT NOT NULL, "
            + "maxPower INTEGER, exp INTEGER)");

        JdbcStatusRepository repository = new JdbcStatusRepository(dataSource);
        repository.init();

        List<Map<String, Object>> columns = jdbcTemplate.queryForList("PRAGMA table_info('players')");
        assertTrue(hasColumn(columns, "username"));
    }

    private JdbcStatusRepository createRepository(Path dbPath) {
        JdbcStatusRepository repository = new JdbcStatusRepository(createDataSource(dbPath));
        repository.init();
        return repository;
    }

    private SQLiteDataSource createDataSource(Path dbPath) {
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + dbPath.toAbsolutePath());
        return dataSource;
    }

    private User buildUser(String username) {
        User user = new User();
        user.setUsername(username);
        user.setPasswordHash("hash");
        user.setSalt("salt");
        user.setNickname("nick-" + username);
        user.setLevel(10);
        user.setExp(1000L);
        user.setGold(500L);
        user.setGems(60L);
        user.setPower(90);
        user.setMaxPower(120L);
        user.setBattlePower(800);
        user.setStatus(UserStatus.ONLINE);
        user.setCreateTime(LocalDateTime.now().minusDays(1));
        user.setUpdateTime(LocalDateTime.now());
        user.setIsOnline(true);
        return user;
    }

    private boolean hasColumn(List<Map<String, Object>> columns, String columnName) {
        return columns.stream()
            .map(column -> String.valueOf(column.get("name")))
            .anyMatch(columnName::equals);
    }
}
