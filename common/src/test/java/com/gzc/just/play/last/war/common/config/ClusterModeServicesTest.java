package com.gzc.just.play.last.war.common.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.share.cache.CacheType;
import com.gzc.just.play.last.war.common.share.cache.impl.RedisCacheService;
import com.gzc.just.play.last.war.common.share.config.DataAccessConfig;
import com.gzc.just.play.last.war.common.share.data.DatabaseType;
import com.gzc.just.play.last.war.common.share.data.impl.MySQLDataAccessService;

/**
 * CLUSTER 形态数据访问与缓存的语义锁门禁（change cluster-mysql-redis 的 S1 / S2 / S3 / S4）。
 *
 * <p>定向测试 SHALL NOT 连接真实 MySQL / Redis：连接参数只做读取断言，失败路径指向不可达地址。
 */
@DisplayName("CLUSTER 形态数据访问与缓存门禁")
class ClusterModeServicesTest {

    private static final String[] BOOTSTRAPS = {
        "login-server/src/main/java/com/gzc/just/play/last/war/loginserver/bootstrap/LoginRuntimeBootstrap.java",
        "gate-server/src/main/java/com/gzc/just/play/last/war/gateserver/bootstrap/GateRuntimeBootstrap.java",
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/bootstrap/SceneRuntimeBootstrap.java",
        "central-server/src/main/java/com/gzc/just/play/last/war/centralserver/bootstrap/CentralRuntimeBootstrap.java",
        "balance-server/src/main/java/com/gzc/just/play/last/war/balanceserver/bootstrap/BalanceRuntimeBootstrap.java",
        "robot-client/src/main/java/com/gzc/just/play/last/war/robotclient/bootstrap/RobotRuntimeBootstrap.java",
        "all-in-one/src/main/java/com/gzc/just/play/last/war/allinone/bootstrap/AllInOneRuntimeBootstrap.java"
    };

    private static final String STALE_REJECT = "CLUSTER deployment mode (MySQL + Redis) is not implemented yet";

    private static final String STALE_JAVADOC = "决策 3";

    private static final String ALL_IN_ONE_APPLICATION =
        "all-in-one/src/main/java/com/gzc/just/play/last/war/allinone/AllInOneApplication.java";

    /**
     * Scenario S1：CLUSTER 工厂与 DataAccessConfig SHALL 返回完整实现，ALL_IN_ONE 形态不变。
     */
    @Test
    @DisplayName("S1 CLUSTER 工厂与配置类返回真实实现")
    void scenarioS1_clusterFactoryReturnsFullImplementations() {
        DeploymentModeFactory factory = new DeploymentModeFactory();
        assertEquals(MySQLDataAccessService.class,
            factory.createDataAccess(DeploymentMode.CLUSTER).getClass());
        assertEquals(RedisCacheService.class,
            factory.createCache(DeploymentMode.CLUSTER).getClass());
        assertEquals(DatabaseType.MYSQL, factory.createDataAccess(DeploymentMode.CLUSTER).getDatabaseType());
        assertEquals(CacheType.REDIS, factory.createCache(DeploymentMode.CLUSTER).getCacheType());

        DataAccessConfig config = new DataAccessConfig();
        assertNotNull(config.mysqlDataAccessService(), "mysqlDataAccessService must not be null");
        assertNotNull(config.redisCacheService(), "redisCacheService must not be null");
        assertEquals(DatabaseType.SQLITE, config.sqliteDataAccessService().getDatabaseType());
        assertEquals(CacheType.CAFFEINE, config.caffeineCacheService().getCacheType());
    }

    /**
     * Scenario S2：连接参数 SHALL 从 ServerConfig 快照读取，spring.datasource.url 非空时优先。
     */
    @Test
    @DisplayName("S2 连接参数从配置快照读取且不触网")
    void scenarioS2_configValuesAreReadFromSnapshot() {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("db.host", "db.internal");
        values.put("db.port", "3307");
        values.put("db.name", "lastwar_cluster");
        values.put("spring.datasource.username", "lwuser");
        values.put("spring.datasource.password", "lwpass");
        values.put("redis.host", "redis.internal");
        values.put("redis.port", "6380");
        ServerConfig config = new ServerConfig(values);

        MySQLDataAccessService mysql = (MySQLDataAccessService) new DeploymentModeFactory()
            .createDataAccess(DeploymentMode.CLUSTER, config);
        assertEquals("jdbc:mysql://db.internal:3307/lastwar_cluster", mysql.getJdbcUrl());
        assertEquals("lwuser", mysql.getUsername());
        assertEquals("lwpass", mysql.getPassword());

        RedisCacheService redis = (RedisCacheService) new DeploymentModeFactory()
            .createCache(DeploymentMode.CLUSTER, config);
        assertEquals("redis.internal", redis.getRedisHost());
        assertEquals(6380, redis.getRedisPort());

        Map<String, String> override = new LinkedHashMap<>(values);
        override.put("spring.datasource.url", "jdbc:mysql://override:3310/db");
        MySQLDataAccessService overridden = new MySQLDataAccessService(new ServerConfig(override));
        assertEquals("jdbc:mysql://override:3310/db", overridden.getJdbcUrl());
    }

    /**
     * Scenario S3：两个实现类 SHALL 覆盖接口全部方法，连接失败 SHALL 显式抛错（不静默降级）。
     */
    @Test
    @DisplayName("S3 接口方法完整且失败显式")
    void scenarioS3_interfacesCompleteAndFailuresAreExplicit() {
        assertNoAbstractMethods(MySQLDataAccessService.class);
        assertNoAbstractMethods(RedisCacheService.class);

        Map<String, String> values = new LinkedHashMap<>();
        values.put("spring.datasource.url",
            "jdbc:mysql://127.0.0.1:1/lastwar?connectTimeout=500&socketTimeout=500");
        MySQLDataAccessService mysql = new MySQLDataAccessService(new ServerConfig(values));
        try {
            mysql.count(String.class);
            fail("MySQL connection failure must be explicit");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("Failed to open MySQL connection"),
                "unexpected failure message: " + expected.getMessage());
        }

        Map<String, String> redisValues = new LinkedHashMap<>();
        redisValues.put("redis.host", "127.0.0.1");
        redisValues.put("redis.port", "1");
        RedisCacheService redis = new RedisCacheService(new ServerConfig(redisValues));
        assertEquals(CacheType.REDIS, redis.getCacheType());
        assertNotNull(redis.getStats());
    }

    /**
     * Scenario S4：6 个 RuntimeBootstrap SHALL NOT 残留 CLUSTER 拒绝，all-in-one SHALL 显式构造。
     *
     * @throws IOException 读取源码失败时抛出
     */
    @Test
    @DisplayName("S4 六处解禁且全库无残留")
    void scenarioS4_bootstrapsAllowCluster() throws IOException {
        for (String rel : BOOTSTRAPS) {
            String content = read(rel);
            assertFalse(content.contains(STALE_REJECT), rel + " still rejects CLUSTER");
            assertFalse(content.contains(STALE_JAVADOC), rel + " still has stale Javadoc");
        }
        assertFalse(read(ALL_IN_ONE_APPLICATION).contains(STALE_JAVADOC),
            "AllInOneApplication still has stale Javadoc");
        String allInOne = read(BOOTSTRAPS[BOOTSTRAPS.length - 1]);
        assertTrue(allInOne.contains("createDataAccess(mode, config)"),
            "AllInOneRuntimeBootstrap must construct data access by mode");
        assertTrue(allInOne.contains("createCache(mode, config)"),
            "AllInOneRuntimeBootstrap must construct cache by mode");
    }

    /** 断言实现类没有遗留 abstract 方法。 */
    private static void assertNoAbstractMethods(Class<?> type) {
        Method[] methods = type.getMethods();
        for (int i = 0; i < methods.length; i++) {
            assertFalse(Modifier.isAbstract(methods[i].getModifiers()),
                type.getSimpleName() + " has abstract method " + methods[i].getName());
        }
    }

    /** 读取仓库内文本文件。 */
    private static String read(String rel) {
        Path path = repoRoot().resolve(rel);
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException e) {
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
