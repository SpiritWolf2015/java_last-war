package com.gzc.just.play.last.war.centralserver.repository;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import javax.inject.Inject;
import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.common.compat.GeneratedKeyHolder;
import com.gzc.just.play.last.war.common.compat.JdbcTemplate;
import com.gzc.just.play.last.war.common.compat.KeyHolder;
import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

public class JdbcStatusRepository implements StatusRepository, ProcessDao {

    private static final Logger LOGGER = LoggerFactory.getLogger(JdbcStatusRepository.class);

    private final JdbcTemplate jdbcTemplate;

    /**
     * 构造状态仓储，运行期数据源由图注入。
     *
     * @param dataSource 运行期数据源
     */
    @Inject
    public JdbcStatusRepository(DataSource dataSource) {
        this.jdbcTemplate = new JdbcTemplate(dataSource);
    }

    /** 由启动壳显式调用。 */
    public void init() {
        enableForeignKeys();
        migratePasswordField();
        createSchema();
        createEntityTables();
        migrateLegacyUsersTable();
        normalizePlayerSchema();
    }

    private void enableForeignKeys() {
        jdbcTemplate.execute("PRAGMA foreign_keys = ON");
    }

    /**
     * 处理旧版本数据库中可能存在的password字段问题
     * 如果players表中存在password字段，完全重建表以确保结构正确
     */
    private void migratePasswordField() {
        try {
            Map<String, String> columns = getTableColumns("players");

            // 如果存在password字段，表示表结构有问题，需要完全重建
            if (columns.containsKey("password")) {
                LOGGER.info("Found legacy 'password' field in players table, recreating table with correct schema");

                // 1. 备份现有数据
                jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS players_backup AS SELECT * FROM players");

                // 2. 删除旧表
                jdbcTemplate.execute("DROP TABLE players");

                // 3. 创建新表
                String createTableSql = """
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
                        total_battle_count INTEGER NOT NULL DEFAULT 0,
                        total_kills INTEGER NOT NULL DEFAULT 0,
                        total_deaths INTEGER NOT NULL DEFAULT 0,
                        total_assists INTEGER NOT NULL DEFAULT 0,
                        total_destroy_buildings INTEGER NOT NULL DEFAULT 0,
                        total_last_hits INTEGER NOT NULL DEFAULT 0,
                        total_diamond_used INTEGER NOT NULL DEFAULT 0,
                        total_gold_used INTEGER NOT NULL DEFAULT 0,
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
                    """;
                jdbcTemplate.execute(createTableSql);

                // 4. 恢复数据
                String restoreSql = """
                    INSERT INTO players (
                        player_id, username, password_hash, salt, nickname, head_id, gender, level,
                        experience, gold, diamond, gems, power, max_power, last_power_recover_time,
                        guild_id, main_character_id, battle_power, win_count, lose_count, total_battle_count,
                        total_kills, total_deaths, total_assists, total_destroy_buildings, total_last_hits,
                        total_diamond_used, total_gold_used, rank_score, rank_tier, status, last_login_time,
                        last_logout_time, create_time, update_time, is_vip, vip_level, vip_expire_time,
                        remarks, is_online
                    )
                    SELECT
                        player_id, username,
                        COALESCE(password_hash,
                            CASE
                                WHEN password IS NOT NULL THEN password
                                ELSE 'default_hash'
                            END
                        ) AS password_hash,
                        COALESCE(salt, 'default_salt') AS salt,
                        nickname, head_id, gender, level,
                        experience, gold, diamond, gems, power, max_power, last_power_recover_time,
                        guild_id, main_character_id, battle_power, win_count, lose_count,
                        COALESCE(total_battle_count, 0), COALESCE(total_kills, 0), COALESCE(total_deaths, 0),
                        COALESCE(total_assists, 0), COALESCE(total_destroy_buildings, 0), COALESCE(total_last_hits, 0),
                        COALESCE(total_diamond_used, 0), COALESCE(total_gold_used, 0), rank_score,
                        rank_tier, status, last_login_time, last_logout_time, create_time,
                        update_time, is_vip, vip_level, vip_expire_time, remarks, is_online
                    FROM players_backup
                    """;
                try {
                    jdbcTemplate.update(restoreSql);
                } catch (Exception e) {
                    LOGGER.warn("Could not restore data from backup, continuing with empty table: {}", e.getMessage());
                }

                // 5. 删除备份表
                jdbcTemplate.execute("DROP TABLE players_backup");

                // 6. 创建索引
                jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_players_username ON players(username)");
                jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_players_status ON players(status)");
                jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_players_rank ON players(rank_score)");

                LOGGER.info("Successfully recreated players table with correct schema");
            } else {
                // 如果没有password字段，只是确保password_hash和salt字段存在
                if (!columns.containsKey("password_hash")) {
                    String addColumnSql =
                        "ALTER TABLE players ADD COLUMN password_hash TEXT NOT NULL DEFAULT 'default_hash'";
                    jdbcTemplate.execute(addColumnSql);
                    LOGGER.info("Added password_hash column with default value");
                }

                if (!columns.containsKey("salt")) {
                    String addColumnSql = "ALTER TABLE players ADD COLUMN salt TEXT NOT NULL DEFAULT 'default_salt'";
                    jdbcTemplate.execute(addColumnSql);
                    LOGGER.info("Added salt column with default value");
                }

                // 确保没有NULL值
                jdbcTemplate.update("UPDATE players SET password_hash = 'default_hash' WHERE password_hash IS NULL");
                jdbcTemplate.update("UPDATE players SET salt = 'default_salt' WHERE salt IS NULL");
            }

        } catch (Exception e) {
            LOGGER.error("Error migrating password field", e);
            // 不抛出异常，允许继续创建表
        }
    }

    private void createSchema() {
        List<String> statements = List.of(
            """
                    CREATE TABLE IF NOT EXISTS players (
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
                        total_battle_count INTEGER NOT NULL DEFAULT 0,
                        total_kills INTEGER NOT NULL DEFAULT 0,
                        total_deaths INTEGER NOT NULL DEFAULT 0,
                        total_assists INTEGER NOT NULL DEFAULT 0,
                        total_destroy_buildings INTEGER NOT NULL DEFAULT 0,
                        total_last_hits INTEGER NOT NULL DEFAULT 0,
                        total_diamond_used INTEGER NOT NULL DEFAULT 0,
                        total_gold_used INTEGER NOT NULL DEFAULT 0,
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
                """,
            "CREATE INDEX IF NOT EXISTS idx_players_username ON players(username)",
            "CREATE INDEX IF NOT EXISTS idx_players_status ON players(status)",
            "CREATE INDEX IF NOT EXISTS idx_players_rank ON players(rank_score)",
            """
                    CREATE TABLE IF NOT EXISTS player_attributes (
                        attribute_id INTEGER PRIMARY KEY AUTOINCREMENT,
                        player_id INTEGER NOT NULL,
                        attribute_type INTEGER NOT NULL,
                        base_value INTEGER NOT NULL DEFAULT 0,
                        current_value INTEGER NOT NULL DEFAULT 0,
                        created_at TEXT NOT NULL,
                        FOREIGN KEY (player_id) REFERENCES players(player_id) ON DELETE CASCADE
                    )
                """,
            "CREATE INDEX IF NOT EXISTS idx_player_attributes_player ON player_attributes(player_id)",
            """
                    CREATE TABLE IF NOT EXISTS player_inventory (
                        inventory_id INTEGER PRIMARY KEY AUTOINCREMENT,
                        player_id INTEGER NOT NULL,
                        item_id INTEGER NOT NULL,
                        item_name TEXT,
                        item_type INTEGER,
                        quantity INTEGER NOT NULL DEFAULT 0,
                        is_equipped INTEGER NOT NULL DEFAULT 0,
                        created_at TEXT NOT NULL,
                        FOREIGN KEY (player_id) REFERENCES players(player_id) ON DELETE CASCADE,
                        UNIQUE(player_id, item_id)
                    )
                """,
            "CREATE INDEX IF NOT EXISTS idx_player_inventory_player ON player_inventory(player_id)",
            """
                    CREATE TABLE IF NOT EXISTS player_achievements (
                        record_id INTEGER PRIMARY KEY AUTOINCREMENT,
                        player_id INTEGER NOT NULL,
                        achievement_id INTEGER NOT NULL,
                        achievement_name TEXT,
                        progress INTEGER NOT NULL DEFAULT 0,
                        is_completed INTEGER NOT NULL DEFAULT 0,
                        completed_at TEXT,
                        FOREIGN KEY (player_id) REFERENCES players(player_id) ON DELETE CASCADE,
                        UNIQUE(player_id, achievement_id)
                    )
                """,
            "CREATE INDEX IF NOT EXISTS idx_player_achievements_player ON player_achievements(player_id)",
            """
                    CREATE TABLE IF NOT EXISTS player_friends (
                        player_id INTEGER NOT NULL,
                        friend_id INTEGER NOT NULL,
                        status INTEGER NOT NULL DEFAULT 0,
                        request_time TEXT NOT NULL,
                        PRIMARY KEY (player_id, friend_id),
                        FOREIGN KEY (player_id) REFERENCES players(player_id) ON DELETE CASCADE,
                        FOREIGN KEY (friend_id) REFERENCES players(player_id) ON DELETE CASCADE
                    )
                """,
            """
                    CREATE TABLE IF NOT EXISTS teams (
                        team_id INTEGER PRIMARY KEY AUTOINCREMENT,
                        team_name TEXT NOT NULL,
                        leader_player_id INTEGER,
                        max_members INTEGER NOT NULL DEFAULT 5,
                        current_members INTEGER NOT NULL DEFAULT 0,
                        team_level INTEGER NOT NULL DEFAULT 1,
                        create_time TEXT NOT NULL,
                        FOREIGN KEY (leader_player_id) REFERENCES players(player_id) ON DELETE SET NULL
                    )
                """,
            "CREATE INDEX IF NOT EXISTS idx_teams_leader ON teams(leader_player_id)",
            """
                    CREATE TABLE IF NOT EXISTS team_members (
                        member_id INTEGER PRIMARY KEY AUTOINCREMENT,
                        team_id INTEGER NOT NULL,
                        player_id INTEGER NOT NULL,
                        role INTEGER NOT NULL DEFAULT 0,
                        join_time TEXT NOT NULL,
                        contribution INTEGER NOT NULL DEFAULT 0,
                        UNIQUE(team_id, player_id),
                        FOREIGN KEY (team_id) REFERENCES teams(team_id) ON DELETE CASCADE,
                        FOREIGN KEY (player_id) REFERENCES players(player_id) ON DELETE CASCADE
                    )
                """,
            "CREATE INDEX IF NOT EXISTS idx_team_members_player ON team_members(player_id)",
            """
                    CREATE TABLE IF NOT EXISTS team_invitations (
                        invitation_id INTEGER PRIMARY KEY AUTOINCREMENT,
                        team_id INTEGER NOT NULL,
                        inviter_id INTEGER NOT NULL,
                        invitee_id INTEGER NOT NULL,
                        status INTEGER NOT NULL DEFAULT 0,
                        invite_time TEXT NOT NULL,
                        FOREIGN KEY (team_id) REFERENCES teams(team_id) ON DELETE CASCADE,
                        FOREIGN KEY (inviter_id) REFERENCES players(player_id) ON DELETE CASCADE,
                        FOREIGN KEY (invitee_id) REFERENCES players(player_id) ON DELETE CASCADE
                    )
                """,
            "CREATE INDEX IF NOT EXISTS idx_team_invitations_invitee ON team_invitations(invitee_id)",
            """
                    CREATE TABLE IF NOT EXISTS battles (
                        battle_id INTEGER PRIMARY KEY AUTOINCREMENT,
                        battle_type INTEGER NOT NULL,
                        map_id INTEGER NOT NULL,
                        status INTEGER NOT NULL,
                        start_time TEXT NOT NULL,
                        end_time TEXT,
                        winner_side INTEGER,
                        winner_id INTEGER,
                        FOREIGN KEY (winner_id) REFERENCES players(player_id) ON DELETE SET NULL
                    )
                """,
            "CREATE INDEX IF NOT EXISTS idx_battles_status ON battles(status)",
            """
                    CREATE TABLE IF NOT EXISTS battle_participants (
                        participant_id INTEGER PRIMARY KEY AUTOINCREMENT,
                        battle_id INTEGER NOT NULL,
                        player_id INTEGER,
                        side INTEGER NOT NULL,
                        is_survived INTEGER NOT NULL DEFAULT 0,
                        kills INTEGER NOT NULL DEFAULT 0,
                        deaths INTEGER NOT NULL DEFAULT 0,
                        FOREIGN KEY (battle_id) REFERENCES battles(battle_id) ON DELETE CASCADE,
                        FOREIGN KEY (player_id) REFERENCES players(player_id) ON DELETE SET NULL
                    )
                """,
            "CREATE INDEX IF NOT EXISTS idx_battle_participants_battle ON battle_participants(battle_id)",
            """
                    CREATE TABLE IF NOT EXISTS battle_events (
                        event_id INTEGER PRIMARY KEY AUTOINCREMENT,
                        battle_id INTEGER NOT NULL,
                        event_time TEXT NOT NULL,
                        source_id INTEGER,
                        target_id INTEGER,
                        event_type INTEGER NOT NULL,
                        sequence_number INTEGER NOT NULL,
                        FOREIGN KEY (battle_id) REFERENCES battles(battle_id) ON DELETE CASCADE
                    )
                """,
            "CREATE INDEX IF NOT EXISTS idx_battle_events_battle ON battle_events(battle_id, sequence_number)",
            """
                    CREATE TABLE IF NOT EXISTS npc_configs (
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
                """,
            """
                    CREATE TABLE IF NOT EXISTS npc_instances (
                        instance_id INTEGER PRIMARY KEY AUTOINCREMENT,
                        npc_id INTEGER NOT NULL,
                        map_id INTEGER NOT NULL,
                        position_x INTEGER NOT NULL DEFAULT 0,
                        position_y INTEGER NOT NULL DEFAULT 0,
                        position_z INTEGER NOT NULL DEFAULT 0,
                        is_alive INTEGER NOT NULL DEFAULT 1,
                        spawn_time TEXT NOT NULL,
                        FOREIGN KEY (npc_id) REFERENCES npc_configs(npc_id) ON DELETE CASCADE
                    )
                """,
            "CREATE INDEX IF NOT EXISTS idx_npc_instances_map ON npc_instances(map_id)",
            """
                    CREATE TABLE IF NOT EXISTS game_configs (
                        config_id INTEGER PRIMARY KEY AUTOINCREMENT,
                        config_key TEXT NOT NULL UNIQUE,
                        config_value TEXT NOT NULL,
                        config_type TEXT,
                        config_group TEXT
                    )
                """,
            """
                    CREATE TABLE IF NOT EXISTS game_logs (
                        log_id INTEGER PRIMARY KEY AUTOINCREMENT,
                        log_type INTEGER NOT NULL,
                        player_id INTEGER,
                        session_id TEXT,
                        action TEXT,
                        description TEXT,
                        created_at TEXT NOT NULL,
                        FOREIGN KEY (player_id) REFERENCES players(player_id) ON DELETE SET NULL
                    )
                """,
            "CREATE INDEX IF NOT EXISTS idx_game_logs_player ON game_logs(player_id)");

        for (String statement : statements) {
            jdbcTemplate.execute(statement);
        }
    }

    /**
     * 补齐 central 12 个 CrudRepository 子接口的实体表，列名对齐 {@code @Column} 与 schema.sql。
     *
     * <p>schema.sql 是 MySQL 方言（AUTO_INCREMENT / ENGINE / 内联 INDEX），不能直接给 SQLite 执行；
     * 本方法以 SQLite 方言维护同一份表清单，由清单一致性门禁锁定两者不漂移。
     * IF NOT EXISTS 保证旧库 ./data/dev.db 下次启动只补缺表，不丢已有数据。
     */
    private void createEntityTables() {
        List<String> statements = List.of(
            """
                    CREATE TABLE IF NOT EXISTS gameuser_hero (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        user_id INTEGER,
                        hero_id INTEGER,
                        hero_end_time INTEGER,
                        hero_buy_time INTEGER
                    )
                """,
            """
                    CREATE TABLE IF NOT EXISTS inventory (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        player_id INTEGER,
                        max_slots INTEGER,
                        used_slots INTEGER,
                        create_time INTEGER
                    )
                """,
            """
                    CREATE TABLE IF NOT EXISTS item_stack (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        inventory_id INTEGER,
                        item_id INTEGER,
                        quantity INTEGER,
                        create_time INTEGER
                    )
                """,
            """
                    CREATE TABLE IF NOT EXISTS quest_progress (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        player_id INTEGER,
                        quest_id INTEGER,
                        status VARCHAR(32),
                        progress INTEGER,
                        accept_time INTEGER,
                        finish_time INTEGER,
                        complete_time INTEGER
                    )
                """,
            """
                    CREATE TABLE IF NOT EXISTS item (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        name VARCHAR(128),
                        description VARCHAR(512),
                        type VARCHAR(64),
                        max_stack INTEGER,
                        stackable BOOLEAN DEFAULT FALSE,
                        usable BOOLEAN DEFAULT FALSE,
                        tradable BOOLEAN DEFAULT FALSE,
                        sell_price INTEGER,
                        icon_id INTEGER
                    )
                """,
            """
                    CREATE TABLE IF NOT EXISTS guild (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        name VARCHAR(64),
                        description VARCHAR(512),
                        leader_id INTEGER,
                        level INTEGER,
                        exp INTEGER,
                        member_count INTEGER,
                        max_members INTEGER,
                        create_time INTEGER,
                        announcement VARCHAR(512),
                        icon_id INTEGER
                    )
                """,
            """
                    CREATE TABLE IF NOT EXISTS characters (
                        character_id INTEGER PRIMARY KEY AUTOINCREMENT,
                        user_id INTEGER,
                        character_name VARCHAR(64),
                        character_class INTEGER,
                        level INTEGER,
                        exp INTEGER,
                        attack INTEGER,
                        defense INTEGER,
                        health INTEGER,
                        max_health INTEGER,
                        speed INTEGER,
                        intelligence INTEGER,
                        stamina INTEGER,
                        battle_power INTEGER,
                        equip_ids VARCHAR(512),
                        skill_ids VARCHAR(512),
                        create_time DATETIME,
                        update_time DATETIME,
                        is_main BOOLEAN DEFAULT FALSE
                    )
                """,
            """
                    CREATE TABLE IF NOT EXISTS quests (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        name VARCHAR(128),
                        description VARCHAR(512),
                        type VARCHAR(64),
                        level_required INTEGER,
                        target_value INTEGER,
                        gold_reward INTEGER,
                        diamond_reward INTEGER,
                        exp_reward INTEGER,
                        prerequisites TEXT
                    )
                """,
            """
                    CREATE TABLE IF NOT EXISTS guild_member (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        guild_id INTEGER,
                        player_id INTEGER,
                        player_name VARCHAR(64),
                        level INTEGER,
                        role VARCHAR(32),
                        contribution INTEGER,
                        join_time INTEGER
                    )
                """,
            """
                    CREATE TABLE IF NOT EXISTS gameuser_guide (
                        obj_id INTEGER PRIMARY KEY,
                        obj_cs_guide_com_steps VARCHAR(128),
                        obj_ss_battle_steps VARCHAR(128)
                    )
                """);

        for (String statement : statements) {
            jdbcTemplate.execute(statement);
        }
    }

    private void normalizePlayerSchema() {
        if (!tableExists("players")) {
            return;
        }

        if (columnExists("players", "id")) {
            handleLegacyIdColumn();
        }

        renameColumnIfExists("players", "maxPower", "max_power");
        renameColumnIfExists("players", "exp", "experience");

        ensurePlayerColumnExists("salt", "TEXT NOT NULL DEFAULT 'default_salt'", "default_salt");
        ensurePlayerColumnExists("head_id", "INTEGER NOT NULL DEFAULT 1", 1);
        ensurePlayerColumnExists("gender", "INTEGER NOT NULL DEFAULT 1", 1);
        ensurePlayerColumnExists("experience", "INTEGER NOT NULL DEFAULT 0", 0);
        ensurePlayerColumnExists("diamond", "INTEGER NOT NULL DEFAULT 0", 0);
        ensurePlayerColumnExists("max_power", "INTEGER NOT NULL DEFAULT 100", 100);
        ensurePlayerColumnExists("total_battle_count", "INTEGER NOT NULL DEFAULT 0", 0);
        ensurePlayerColumnExists("total_kills", "INTEGER NOT NULL DEFAULT 0", 0);
        ensurePlayerColumnExists("total_deaths", "INTEGER NOT NULL DEFAULT 0", 0);
        ensurePlayerColumnExists("total_assists", "INTEGER NOT NULL DEFAULT 0", 0);
        ensurePlayerColumnExists("total_destroy_buildings", "INTEGER NOT NULL DEFAULT 0", 0);
        ensurePlayerColumnExists("total_last_hits", "INTEGER NOT NULL DEFAULT 0", 0);
        ensurePlayerColumnExists("total_diamond_used", "INTEGER NOT NULL DEFAULT 0", 0L);
        ensurePlayerColumnExists("total_gold_used", "INTEGER NOT NULL DEFAULT 0", 0L);
        ensurePlayerColumnExists("is_online", "INTEGER NOT NULL DEFAULT 0", 0);
    }

    private void normalizePlayerAchievementSchema() {
        if (!tableExists("player_achievements")) {
            return;
        }

        renameColumnIfExists("player_achievements", "record_id", "id");
        ensureColumnExists("player_achievements", "achievement_name", "TEXT NOT NULL DEFAULT ''", "");
        ensureColumnExists("player_achievements", "total_progress", "INTEGER NOT NULL DEFAULT 1", 1);
        ensureColumnExists("player_achievements", "claimed_rewards", "INTEGER NOT NULL DEFAULT 0", 0);
        ensureColumnExists("player_achievements", "claimed_at", "TEXT", null);
        ensureColumnExists("player_achievements", "created_at", "TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP",
            "1970-01-01T00:00:00");
        ensureColumnExists("player_achievements", "updated_at", "TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP",
            "1970-01-01T00:00:00");
    }

    private void handleLegacyIdColumn() {
        try {
            Long existingRows = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM players", Long.class);
            long rowCount = existingRows != null ? existingRows : 0L;
            LOGGER.warn(
                "Detected legacy 'players.id' column with {} existing rows. Rebuilding players table to canonical schema.",
                rowCount);
            rebuildPlayersTableFromLegacySchema();
        } catch (Exception e) {
            LOGGER.error(
                "Failed to rebuild legacy 'players' table automatically. Please back up and remove the SQLite file manually.",
                e);
        }
    }

    private void migrateLegacyUsersTable() {

        if (!tableExists("users")) {
            return;
        }
        LOGGER.info("Migrating legacy 'users' table into 'players'");
        jdbcTemplate.execute(
            """
                    INSERT INTO players (player_id, username, password_hash, salt, nickname, head_id, gender, level,
                                         experience, gold, gems, power, max_power, last_power_recover_time, guild_id,
                                         main_character_id, battle_power, win_count, lose_count, rank_score, rank_tier,
                                         status, last_login_time, last_logout_time, create_time, update_time, is_vip,
                                         vip_level, vip_expire_time, remarks, is_online)
                    SELECT user_id, username, password_hash, 'default_salt', nickname, 1, 1, level,
                           exp, gold, gems, power, max_power, last_power_recover_time, guild_id,
                           main_character_id, battle_power, win_count, lose_count, rank_score, rank_tier,
                           status, last_login_time, last_logout_time, create_time, update_time, is_vip,
                           vip_level, vip_expire_time, remarks, CASE WHEN status = 'ONLINE' THEN 1 ELSE 0 END
                    FROM users
                """);
        jdbcTemplate.execute("DROP TABLE users");
    }

    private boolean tableExists(String tableName) {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name = ?",
            Integer.class,
            tableName);
        return count != null && count > 0;
    }

    private boolean columnExists(String tableName, String columnName) {
        String sql = "SELECT COUNT(*) FROM pragma_table_info('" + tableName + "') WHERE name = ?";
        Integer count = jdbcTemplate.queryForObject(
            sql,
            Integer.class,
            columnName);
        return count != null && count > 0;
    }

    private void renameColumnIfExists(String tableName, String oldColumn, String newColumn) {
        try {
            if (columnExists(tableName, oldColumn) && !columnExists(tableName, newColumn)) {
                String alterSql = "ALTER TABLE " + tableName + " RENAME COLUMN " + oldColumn + " TO " + newColumn;
                jdbcTemplate.execute(alterSql);
                LOGGER.info("Renamed column '{}' to '{}' in table '{}'", oldColumn, newColumn, tableName);
            }
        } catch (Exception e) {
            LOGGER.error("Failed to rename column '{}' to '{}' in table '{}'", oldColumn, newColumn, tableName, e);
        }
    }

    private void rebuildPlayersTableFromLegacySchema() {
        LOGGER.warn("Detected legacy players table without 'player_id'. Rebuilding schema...");
        boolean migrated = false;
        try {
            jdbcTemplate.execute("PRAGMA foreign_keys = OFF");
            jdbcTemplate.execute("ALTER TABLE players RENAME TO players_legacy");
            createSchema();
            Map<String, String> legacyColumns = getTableColumns("players_legacy");
            String migrationSql = buildPlayersMigrationInsert(legacyColumns);
            jdbcTemplate.execute(migrationSql);
            jdbcTemplate.execute("DROP TABLE players_legacy");
            migrated = true;
            LOGGER.info("Successfully rebuilt players table to new schema.");
        } catch (Exception e) {
            LOGGER.error("Failed to rebuild legacy players table", e);
            if (tableExists("players_legacy") && !tableExists("players")) {
                jdbcTemplate.execute("ALTER TABLE players_legacy RENAME TO players");
            }
        } finally {
            jdbcTemplate.execute("PRAGMA foreign_keys = ON");
            if (!migrated && !tableExists("players") && tableExists("players_legacy")) {
                jdbcTemplate.execute("ALTER TABLE players_legacy RENAME TO players");
            }
        }
    }

    private void ensurePlayerColumnExists(String columnName, String definition, Object defaultValueForNulls) {
        ensureColumnExists("players", columnName, definition, defaultValueForNulls);
    }

    private void ensureColumnExists(String tableName, String columnName, String definition,
        Object defaultValueForNulls) {

        try {

            if (!columnExists(tableName, columnName)) {
                String alterSql = "ALTER TABLE " + tableName + " ADD COLUMN " + columnName + " " + definition;
                jdbcTemplate.execute(alterSql);
                LOGGER.info("Added missing column '{}' to {} table", columnName, tableName);
            }
            if (defaultValueForNulls != null) {
                String updateSql =
                    "UPDATE " + tableName + " SET " + columnName + " = ? WHERE " + columnName + " IS NULL";
                jdbcTemplate.update(updateSql, defaultValueForNulls);
            }
        } catch (Exception e) {
            LOGGER.error("Failed to ensure column '{}' exists in {} table", columnName, tableName, e);
        }
    }

    private Map<String, String> getTableColumns(String tableName) {
        String sql = "PRAGMA table_info('" + tableName + "')";
        List<String> columnNames = jdbcTemplate.query(sql, new ColumnNameRowMapper());
        Map<String, String> columns = new HashMap<>();
        for (String name : columnNames) {
            if (name != null) {
                columns.put(name.toLowerCase(Locale.ROOT), name);
            }
        }
        return columns;
    }

    private String buildPlayersMigrationInsert(Map<String, String> legacyColumns) {
        String playerIdExpr = columnOrDefault(legacyColumns, "NULL", "player_id", "user_id", "id");
        String usernameExpr = columnOrDefault(legacyColumns, "'unknown'", "username");
        String passwordExpr = columnOrDefault(legacyColumns, "'default_hash'", "password_hash");
        String saltExpr = columnOrDefault(legacyColumns, "'default_salt'", "salt");
        String nicknameExpr = columnOrDefault(legacyColumns, usernameExpr, "nickname");
        String headIdExpr = columnOrDefault(legacyColumns, "1", "head_id");
        String genderExpr = columnOrDefault(legacyColumns, "1", "gender");
        String levelExpr = columnOrDefault(legacyColumns, "1", "level");
        String experienceExpr = columnOrDefault(legacyColumns, "0", "experience", "exp");
        String goldExpr = columnOrDefault(legacyColumns, "0", "gold");
        String diamondExpr = columnOrDefault(legacyColumns, "0", "diamond", "gems");
        String gemsExpr = columnOrDefault(legacyColumns, "0", "gems");
        String powerExpr = columnOrDefault(legacyColumns, "100", "power");

        String maxPowerExpr = columnOrDefault(legacyColumns, "100", "max_power", "maxPower");
        String lastPowerExpr = columnOrDefault(legacyColumns, "NULL", "last_power_recover_time");
        String guildExpr = columnOrDefault(legacyColumns, "NULL", "guild_id");
        String mainCharacterExpr = columnOrDefault(legacyColumns, "NULL", "main_character_id");
        String battlePowerExpr = columnOrDefault(legacyColumns, "0", "battle_power");
        String winExpr = columnOrDefault(legacyColumns, "0", "win_count");
        String loseExpr = columnOrDefault(legacyColumns, "0", "lose_count");
        String totalBattleCountExpr = columnOrDefault(legacyColumns, "0", "total_battle_count");
        String totalKillsExpr = columnOrDefault(legacyColumns, "0", "total_kills");
        String totalDeathsExpr = columnOrDefault(legacyColumns, "0", "total_deaths");
        String totalAssistsExpr = columnOrDefault(legacyColumns, "0", "total_assists");
        String totalDestroyBuildingsExpr = columnOrDefault(legacyColumns, "0", "total_destroy_buildings");
        String totalLastHitsExpr = columnOrDefault(legacyColumns, "0", "total_last_hits");
        String totalDiamondUsedExpr = columnOrDefault(legacyColumns, "0", "total_diamond_used");
        String totalGoldUsedExpr = columnOrDefault(legacyColumns, "0", "total_gold_used");
        String rankScoreExpr = columnOrDefault(legacyColumns, "0", "rank_score");
        String rankTierExpr = columnOrDefault(legacyColumns, "0", "rank_tier");
        String statusColumn = findColumn(legacyColumns, "status");
        String statusExpr = statusColumn != null ? statusColumn : "'OFFLINE'";
        String lastLoginExpr = columnOrDefault(legacyColumns, "NULL", "last_login_time");
        String lastLogoutExpr = columnOrDefault(legacyColumns, "NULL", "last_logout_time");
        String createTimeExpr = columnOrDefault(legacyColumns, "datetime('now')", "create_time");
        String updateTimeExpr = columnOrDefault(legacyColumns, "datetime('now')", "update_time");
        String isVipExpr = columnOrDefault(legacyColumns, "0", "is_vip");
        String vipLevelExpr = columnOrDefault(legacyColumns, "0", "vip_level");
        String vipExpireExpr = columnOrDefault(legacyColumns, "NULL", "vip_expire_time");
        String remarksExpr = columnOrDefault(legacyColumns, "NULL", "remarks");
        String isOnlineColumn = findColumn(legacyColumns, "is_online");
        String isOnlineExpr = isOnlineColumn != null
            ? isOnlineColumn
            : (statusColumn != null ? "CASE WHEN " + statusColumn + " = 'ONLINE' THEN 1 ELSE 0 END" : "0");

        String columnList = String.join(", ", Arrays.asList(
            "player_id", "username", "password_hash", "salt", "nickname", "head_id", "gender",
            "level", "experience", "gold", "diamond", "gems", "power", "max_power", "last_power_recover_time",

            "guild_id", "main_character_id", "battle_power", "win_count", "lose_count", "total_battle_count",
            "total_kills", "total_deaths", "total_assists", "total_destroy_buildings", "total_last_hits",
            "total_diamond_used", "total_gold_used", "rank_score", "rank_tier", "status", "last_login_time",
            "last_logout_time", "create_time", "update_time", "is_vip", "vip_level", "vip_expire_time",
            "remarks", "is_online"));

        List<String> selectExprs = Arrays.asList(
            playerIdExpr, usernameExpr, passwordExpr, saltExpr, nicknameExpr, headIdExpr, genderExpr,
            levelExpr, experienceExpr, goldExpr, diamondExpr, gemsExpr, powerExpr, maxPowerExpr, lastPowerExpr,

            guildExpr, mainCharacterExpr, battlePowerExpr, winExpr, loseExpr, totalBattleCountExpr,
            totalKillsExpr, totalDeathsExpr, totalAssistsExpr, totalDestroyBuildingsExpr, totalLastHitsExpr,
            totalDiamondUsedExpr, totalGoldUsedExpr, rankScoreExpr, rankTierExpr, statusExpr, lastLoginExpr,
            lastLogoutExpr, createTimeExpr, updateTimeExpr, isVipExpr, vipLevelExpr, vipExpireExpr,
            remarksExpr, isOnlineExpr);

        String selectClause = String.join(",\n                ", selectExprs);

        return String.format("""
                INSERT INTO players (%s)
                SELECT
                    %s
                FROM players_legacy
            """, columnList, selectClause);
    }

    private String columnOrDefault(Map<String, String> columns, String defaultExpr, String... candidates) {
        String column = findColumn(columns, candidates);
        return column != null ? column : defaultExpr;
    }

    private String findColumn(Map<String, String> columns, String... candidates) {
        for (String candidate : candidates) {
            if (candidate == null) {
                continue;
            }
            String actual = columns.get(candidate.toLowerCase(Locale.ROOT));
            if (actual != null) {
                return actual;
            }
        }
        return null;
    }

    @Override
    public User save(User user) {

        if (user.getUserId() == null) {
            return insert(user);
        } else {
            update(user);
            return user;
        }
    }

    private User insert(User user) {
        String sql =
            """
                    INSERT INTO players (
                        username, password_hash, salt, nickname, head_id, gender, level, experience, gold, diamond,
                        gems,
                        power, max_power, last_power_recover_time, guild_id, main_character_id, battle_power,

                        win_count, lose_count, total_battle_count, total_kills, total_deaths, total_assists,
                        total_destroy_buildings, total_last_hits, total_diamond_used, total_gold_used,
                        rank_score, rank_tier, status, last_login_time, last_logout_time,
                        create_time, update_time, is_vip, vip_level, vip_expire_time, remarks, is_online
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                        ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)

                """;

        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(new InsertPlayerStatementCreator(this, sql, user), keyHolder);

        Number key = keyHolder.getKey();
        if (key != null) {
            user.setUserId(key.longValue());
        }
        return user;
    }

    private void update(User user) {
        String sql =
            """
                    UPDATE players SET
                        username=?, password_hash=?, salt=?, nickname=?, head_id=?, gender=?,
                        level=?, experience=?, gold=?,
                        diamond=?,
                        gems=?,
                        power=?, max_power=?, last_power_recover_time=?, guild_id=?, main_character_id=?,
                        battle_power=?,

                        win_count=?, lose_count=?, total_battle_count=?, total_kills=?, total_deaths=?, total_assists=?,
                        total_destroy_buildings=?, total_last_hits=?, total_diamond_used=?, total_gold_used=?,
                        rank_score=?, rank_tier=?, status=?, last_login_time=?, last_logout_time=?,
                        create_time=?, update_time=?, is_vip=?, vip_level=?, vip_expire_time=?, remarks=?, is_online=?
                    WHERE player_id=?
                """;

        jdbcTemplate.update(new UpdatePlayerStatementCreator(this, sql, user));

    }

    void setStatementParams(PreparedStatement ps, User user) throws SQLException {
        ps.setString(1, user.getUsername());
        ps.setString(2, user.getPasswordHash());
        ps.setString(3, user.getSalt());
        ps.setString(4, user.getNickname());
        ps.setInt(5, user.getHeadId() != null ? user.getHeadId() : 1);
        ps.setInt(6, user.getGender() != null ? user.getGender() : 1);
        ps.setInt(7, user.getLevel());
        ps.setLong(8, user.getExp());
        ps.setLong(9, user.getGold());
        long gems = user.getGems();
        ps.setLong(10, gems);
        ps.setLong(11, gems);
        ps.setInt(12, user.getPower());
        ps.setLong(13, user.getMaxPower());
        ps.setString(14, user.getLastPowerRecoverTime() != null ? user.getLastPowerRecoverTime().toString() : null);
        setLongOrNull(ps, 15, user.getGuildId());
        setLongOrNull(ps, 16, user.getMainCharacterId());
        ps.setInt(17, user.getBattlePower());
        ps.setInt(18, user.getWinCount());
        ps.setInt(19, user.getLoseCount());
        ps.setInt(20, user.getTotalBattleCount());
        ps.setInt(21, user.getTotalKills());
        ps.setInt(22, user.getTotalDeaths());
        ps.setInt(23, user.getTotalAssists());
        ps.setInt(24, user.getTotalDestroyBuildings());
        ps.setInt(25, user.getTotalLastHits());
        ps.setLong(26, user.getTotalDiamondUsed());
        ps.setLong(27, user.getTotalGoldUsed());
        ps.setInt(28, user.getRankScore());
        ps.setInt(29, user.getRankTier());
        ps.setString(30, user.getStatus().name());
        ps.setString(31, user.getLastLoginTime() != null ? user.getLastLoginTime().toString() : null);
        ps.setString(32, user.getLastLogoutTime() != null ? user.getLastLogoutTime().toString() : null);
        ps.setString(33,
            user.getCreateTime() != null ? user.getCreateTime().toString() : LocalDateTime.now().toString());
        ps.setString(34,
            user.getUpdateTime() != null ? user.getUpdateTime().toString() : LocalDateTime.now().toString());
        ps.setBoolean(35, Boolean.TRUE.equals(user.getIsVip()));
        ps.setInt(36, user.getVipLevel());
        ps.setString(37, user.getVipExpireTime() != null ? user.getVipExpireTime().toString() : null);
        ps.setString(38, user.getRemarks());
        ps.setBoolean(39, Boolean.TRUE.equals(user.getIsOnline()));
    }

    private void setLongOrNull(PreparedStatement ps, int index, Long value) throws SQLException {
        if (value != null) {
            ps.setLong(index, value);
        } else {
            ps.setNull(index, java.sql.Types.INTEGER);
        }
    }

    @Override
    public Optional<User> findById(Long id) {
        String sql = "SELECT * FROM players WHERE player_id = ?";
        List<User> users = jdbcTemplate.query(sql, new UserRowMapper(), id);
        return users.isEmpty() ? Optional.empty() : Optional.of(users.get(0));
    }

    @Override
    public Optional<User> findByUsername(String username) {
        String sql = "SELECT * FROM players WHERE username = ?";
        List<User> users = jdbcTemplate.query(sql, new UserRowMapper(), username);
        return users.isEmpty() ? Optional.empty() : Optional.of(users.get(0));
    }

    @Override
    public void deleteById(Long id) {
        String sql = "DELETE FROM players WHERE player_id = ?";
        jdbcTemplate.update(sql, id);
    }

    @Override
    public boolean existsById(Long id) {
        String sql = "SELECT count(*) FROM players WHERE player_id = ?";
        Integer count = jdbcTemplate.queryForObject(sql, Integer.class, id);
        return count != null && count > 0;
    }

    @Override
    public List<String> findAllNicknames() {
        List<String> nicknames = new java.util.ArrayList<>();
        List<Map<String, Object>> rows =
            jdbcTemplate.queryForList("SELECT nickname FROM players");
        for (Map<String, Object> row : rows) {
            Object value = row.get("nickname");
            if (value != null && !value.toString().isEmpty()) {
                nicknames.add(value.toString());
            }
        }
        return nicknames;
    }
}
