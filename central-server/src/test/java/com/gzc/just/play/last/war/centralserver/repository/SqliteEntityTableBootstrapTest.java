package com.gzc.just.play.last.war.centralserver.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.sql.DataSource;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.gzc.just.play.last.war.centralserver.hero.JdbcUserHeroRepository;
import com.gzc.just.play.last.war.common.compat.JdbcTemplate;

/**
 * Requirement：CentralServer 启动初始化 SHALL 幂等保证所有实体表存在。
 *
 * <p>对应 spec sqlite-entity-table-bootstrap：S1「旧库启动补齐」由
 * {@code scenarioS1_oldDatabaseGetsEntityTablesCreated} 覆盖，S2「建表清单一致性」由
 * {@code scenarioS2_bootstrapDdlMatchesSchemaSql} 覆盖。
 * 与 CentralJdbcRepositoryTest 的区别：本测试实际执行 JdbcStatusRepository.init()，
 * 后者只检查 schema.sql 文本并用自建 DDL 跑 CRUD，无法发现启动壳未建表。
 * 定向门禁使用临时 SQLite 库，SHALL NOT 连接真实 MySQL。
 */
@DisplayName("SQLite 实体表启动补齐门禁")
class SqliteEntityTableBootstrapTest {

    private static final String[] EXPECTED_TABLES = {
        "gameuser_hero", "player_achievements", "inventory", "item_stack",
        "quest_progress", "item", "players", "guild",
        "characters", "quests", "guild_member"
    };

    /** 只取带列定义的建表语句，排除 players_backup 这类 CREATE TABLE ... AS SELECT 备份表。 */
    private static final Pattern CREATE_TABLE = Pattern.compile("CREATE TABLE IF NOT EXISTS (\\w+)\\s*\\(");

    private static final String SCHEMA_SQL = "central-server/src/main/resources/schema.sql";

    private static final String REPOSITORY_SOURCE =
        "central-server/src/main/java/com/gzc/just/play/last/war/centralserver/repository/"
            + "JdbcStatusRepository.java";

    @TempDir
    Path tempDir;

    /** S1 旧库启动补齐：init() 后 11 张依赖表齐全，且重复 init() 不报错、不丢数据。 */
    @Test
    @DisplayName("S1 旧库启动补齐：init() 后依赖表齐全且幂等")
    void scenarioS1_oldDatabaseGetsEntityTablesCreated() {
        DataSource dataSource = JdbcTestSupport.newDataSource(tempDir.resolve("bootstrap.db"));
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        JdbcStatusRepository repository = new JdbcStatusRepository(jdbcTemplate);

        repository.init();

        for (String table : EXPECTED_TABLES) {
            Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name = ?",
                Integer.class, table);
            assertTrue(count != null && count > 0, "startup init() must create table: " + table);
        }

        // 复现日志报错的查询：SELECT * FROM gameuser_hero WHERE user_id = ?
        JdbcUserHeroRepository heroRepository = new JdbcUserHeroRepository(jdbcTemplate);
        assertTrue(heroRepository.findByUserId(1021L).isEmpty(),
            "gameuser_hero must be queryable after startup init()");

        jdbcTemplate.update("INSERT INTO gameuser_hero (user_id, hero_id) VALUES (?, ?)", 1021L, 1001);
        repository.init();
        assertEquals(1, heroRepository.findByUserId(1021L).size(),
            "repeated startup init() must not drop existing rows");
    }

    /** S2 建表清单一致性：schema.sql 与启动壳源码的表名集合 SHALL 严格相等。 */
    @Test
    @DisplayName("S2 建表清单一致性：schema.sql 与启动壳 DDL 表名集合相等")
    void scenarioS2_bootstrapDdlMatchesSchemaSql() {
        Set<String> schemaTables = tableNames(read(SCHEMA_SQL));
        Set<String> bootstrapTables = tableNames(read(REPOSITORY_SOURCE));
        assertEquals(schemaTables, bootstrapTables,
            "startup bootstrap DDL SHALL cover exactly the tables declared in schema.sql");
    }

    /** 提取源码 / DDL 文本中的 CREATE TABLE IF NOT EXISTS 表名。 */
    private static Set<String> tableNames(String text) {
        Set<String> names = new LinkedHashSet<>();
        Matcher matcher = CREATE_TABLE.matcher(text);
        while (matcher.find()) {
            names.add(matcher.group(1));
        }
        return names;
    }

    /** 读取仓库内 UTF-8 文本文件。 */
    private static String read(String rel) {
        Path path = repoRoot().resolve(rel);
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Failed to read " + path, e);
        }
    }

    /** 从当前工作目录向上定位仓库根。 */
    private static Path repoRoot() {
        Path current = Paths.get("").toAbsolutePath();
        for (int i = 0; i < 4 && current != null; i++) {
            if (Files.isRegularFile(current.resolve("common/pom.xml"))
                && Files.isRegularFile(current.resolve("scene-server/pom.xml"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate repo root from " + Paths.get("").toAbsolutePath());
    }
}
