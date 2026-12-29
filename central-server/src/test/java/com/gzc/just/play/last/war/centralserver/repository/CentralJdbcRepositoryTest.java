package com.gzc.just.play.last.war.centralserver.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;

import jakarta.persistence.Column;
import jakarta.persistence.Id;
import jakarta.persistence.Transient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.gzc.just.play.last.war.centralserver.achievement.repository.JdbcPlayerAchievementRepository;
import com.gzc.just.play.last.war.centralserver.character.repository.JdbcCharacterRepository;
import com.gzc.just.play.last.war.centralserver.guild.repository.JdbcGuildMemberRepository;
import com.gzc.just.play.last.war.centralserver.guild.repository.JdbcGuildRepository;
import com.gzc.just.play.last.war.centralserver.hero.JdbcUserHeroRepository;
import com.gzc.just.play.last.war.centralserver.inventory.repository.JdbcInventoryRepository;
import com.gzc.just.play.last.war.centralserver.inventory.repository.JdbcItemRepository;
import com.gzc.just.play.last.war.centralserver.inventory.repository.JdbcItemStackRepository;
import com.gzc.just.play.last.war.centralserver.quest.repository.JdbcQuestProgressRepository;
import com.gzc.just.play.last.war.centralserver.quest.repository.JdbcQuestRepository;
import com.gzc.just.play.last.war.centralserver.user.repository.JdbcUserRepository;
import com.gzc.just.play.last.war.common.compat.JdbcTemplate;
import com.gzc.just.play.last.war.common.share.persistence.CrudRepository;

/**
 * Requirement：central 12 个 CrudRepository 子接口 SHALL 有原生 JDBC 实现，SHALL NOT 以 null 占位装配。
 *
 * <p>对应 change central-jdbc-repositories 的 spec delta 三个 Scenario：
 * S1 十二个实现可实例化且代表性 CRUD 往返一致；
 * S2 表结构齐全且无 null 占位；
 * S3 接口方法完整且无 abstract 残留。
 * 定向门禁使用临时 SQLite 库，SHALL NOT 连接真实 MySQL。
 */
@DisplayName("central 12 个 Jdbc*Repository 原生实现门禁")
class CentralJdbcRepositoryTest {

    private static final Class<?>[] REPOSITORIES = {
        JdbcUserHeroRepository.class, JdbcPlayerAchievementRepository.class,
        JdbcInventoryRepository.class, JdbcItemStackRepository.class,
        JdbcQuestProgressRepository.class, JdbcItemRepository.class,
        JdbcCentralPlayerRepository.class, JdbcGuildRepository.class,
        JdbcCharacterRepository.class, JdbcQuestRepository.class,
        JdbcUserRepository.class, JdbcGuildMemberRepository.class
    };

    private static final String[] EXPECTED_TABLES = {
        "gameuser_hero", "player_achievements", "inventory", "item_stack",
        "quest_progress", "item", "players", "guild",
        "characters", "quests", "guild_member"
    };

    private static final String[] PLAYER_EXTRA_COLUMNS = {
        "total_battle_count", "total_kills", "total_deaths", "total_assists",
        "total_destroy_buildings", "total_last_hits", "total_diamond_used", "total_gold_used",
        "password", "email", "nick_name", "avatar_url"
    };

    private static final String[] FORBIDDEN_BOOTSTRAP = {
        "new GuildManager(null", "new InventoryManager(null", "new QuestManager(null",
        "new QuestBootstrap(null", "决策 9"
    };

    private static final String BOOTSTRAP_SOURCE =
        "central-server/src/main/java/com/gzc/just/play/last/war/centralserver/bootstrap/"
            + "CentralRuntimeBootstrap.java";

    @TempDir
    Path tempDir;

    /**
     * Scenario S1：十二个实现可实例化且代表性 CRUD 往返一致。
     *
     * @throws Exception 反射构造或 JDBC 往返失败时抛出
     */
    @Test
    @DisplayName("S1 十二个实现可实例化且代表性 CRUD 往返一致")
    void scenarioS1_allRepositoriesRoundTripOnTemporarySqlite() throws Exception {
        Field entityTypeField = AbstractJdbcRepository.class.getDeclaredField("entityType");
        entityTypeField.setAccessible(true);
        Field tableField = AbstractJdbcRepository.class.getDeclaredField("table");
        tableField.setAccessible(true);
        Method save = CrudRepository.class.getMethod("save", Object.class);
        Method count = CrudRepository.class.getMethod("count");
        Method findById = CrudRepository.class.getMethod("findById", Object.class);
        Method findAll = CrudRepository.class.getMethod("findAll");

        for (int i = 0; i < REPOSITORIES.length; i++) {
            DataSource dataSource = JdbcTestSupport.newDataSource(tempDir.resolve("repo-" + i + ".db"));
            JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
            Object repository = instantiate(REPOSITORIES[i], dataSource, jdbcTemplate);
            Class<?> entityType = (Class<?>) entityTypeField.get(repository);
            String table = (String) tableField.get(repository);
            JdbcTestSupport.createTable(dataSource, buildDdl(entityType, table));

            Object entity = entityType.getDeclaredConstructor().newInstance();
            save.invoke(repository, entity);
            Object id = readId(entity);
            assertNotNull(id, "generated id must be back-filled: " + REPOSITORIES[i].getName());
            long total = ((Long) count.invoke(repository)).longValue();
            assertEquals(1L, total, "count mismatch: " + REPOSITORIES[i].getName());
            Optional<?> found = (Optional<?>) findById.invoke(repository, id);
            assertTrue(found.isPresent(), "findById must find saved entity: " + REPOSITORIES[i].getName());
            List<?> all = (List<?>) findAll.invoke(repository);
            assertEquals(1, all.size(), "findAll mismatch: " + REPOSITORIES[i].getName());
        }
    }

    /**
     * Scenario S2：表结构齐全且无 null 占位。
     *
     * @throws Exception 读取 schema.sql 或启动壳源码失败时抛出
     */
    @Test
    @DisplayName("S2 表结构齐全且无 null 占位")
    void scenarioS2_schemaCompleteAndNoNullPlaceholder() throws Exception {
        String schema = read("central-server/src/main/resources/schema.sql");
        for (String table : EXPECTED_TABLES) {
            assertTrue(schema.contains("CREATE TABLE IF NOT EXISTS " + table + " "),
                "schema.sql missing table DDL: " + table);
        }
        for (String column : PLAYER_EXTRA_COLUMNS) {
            assertTrue(schema.contains(column), "schema.sql missing players column: " + column);
        }
        String bootstrap = read(BOOTSTRAP_SOURCE);
        for (String forbidden : FORBIDDEN_BOOTSTRAP) {
            assertFalse(bootstrap.contains(forbidden),
                "null placeholder / gap wording remains: " + forbidden);
        }
    }

    /**
     * Scenario S3：接口方法完整且无 abstract 残留。
     *
     * @throws Exception 反射查询方法失败时抛出
     */
    @Test
    @DisplayName("S3 接口方法完整且无 abstract 残留")
    void scenarioS3_noAbstractMethodRemains() throws Exception {
        for (Class<?> repository : REPOSITORIES) {
            assertFalse(Modifier.isAbstract(repository.getModifiers()),
                "repository must be concrete: " + repository.getName());
            for (Method method : repository.getMethods()) {
                assertFalse(Modifier.isAbstract(method.getModifiers()),
                    "abstract method remains: " + method);
            }
            Class<?>[] interfaces = repository.getInterfaces();
            assertTrue(interfaces.length >= 1,
                "repository must implement its interface: " + repository.getName());
            for (Class<?> contract : interfaces) {
                for (Method declared : contract.getMethods()) {
                    Method concrete = repository.getMethod(
                        declared.getName(), declared.getParameterTypes());
                    assertFalse(Modifier.isAbstract(concrete.getModifiers()),
                        "interface method not implemented: " + declared);
                }
            }
        }
        for (Method declared : CrudRepository.class.getDeclaredMethods()) {
            Method provided = AbstractJdbcRepository.class.getMethod(
                declared.getName(), declared.getParameterTypes());
            assertFalse(Modifier.isAbstract(provided.getModifiers()),
                "standard CRUD method missing from base: " + declared.getName());
        }
    }

    /** 按构造器形态实例化仓储：图构造的 10 个实现接收 DataSource，其余接收 JdbcTemplate。 */
    private static Object instantiate(Class<?> type, DataSource dataSource, JdbcTemplate jdbcTemplate)
        throws Exception {
        try {
            return type.getConstructor(DataSource.class).newInstance(dataSource);
        } catch (NoSuchMethodException e) {
            return type.getConstructor(JdbcTemplate.class).newInstance(jdbcTemplate);
        }
    }

    /** 按实体字段与 jakarta.persistence 注解生成 SQLite 建表 DDL，列名与基类映射同源。 */
    private static String buildDdl(Class<?> entityType, String table) {
        Field[] fields = entityType.getDeclaredFields();
        String idColumn = "id";
        for (Field field : fields) {
            if (field.isAnnotationPresent(Id.class)) {
                idColumn = columnOf(field);
            }
        }
        StringBuilder ddl = new StringBuilder();
        ddl.append("CREATE TABLE IF NOT EXISTS `").append(table)
            .append("` (`").append(idColumn).append("` INTEGER PRIMARY KEY AUTOINCREMENT");
        for (Field field : fields) {
            if (skip(field)) {
                continue;
            }
            String column = columnOf(field);
            if (column.equals(idColumn)) {
                continue;
            }
            ddl.append(", `").append(column).append("` BLOB");
        }
        return ddl.append(")").toString();
    }

    /** 静态 / transient / @Transient 字段不参与持久化。 */
    private static boolean skip(Field field) {
        return Modifier.isStatic(field.getModifiers())
            || Modifier.isTransient(field.getModifiers())
            || field.isAnnotationPresent(Transient.class);
    }

    /** 解析列名：优先 @Column(name)，否则字段名 snake_case。 */
    private static String columnOf(Field field) {
        Column column = field.getAnnotation(Column.class);
        if (column != null && !column.name().isEmpty()) {
            return column.name();
        }
        return snakeCase(field.getName());
    }

    /** 驼峰转下划线，与 AbstractJdbcRepository.snakeCase 一致。 */
    private static String snakeCase(String name) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (Character.isUpperCase(c)) {
                if (i > 0) {
                    builder.append('_');
                }
                builder.append(Character.toLowerCase(c));
            } else {
                builder.append(c);
            }
        }
        return builder.toString();
    }

    /** 读取实体上 @Id 字段的值，供 findById 往返使用。 */
    private static Object readId(Object entity) throws ReflectiveOperationException {
        for (Field field : entity.getClass().getDeclaredFields()) {
            if (field.isAnnotationPresent(Id.class)) {
                field.setAccessible(true);
                return field.get(entity);
            }
        }
        return null;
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
