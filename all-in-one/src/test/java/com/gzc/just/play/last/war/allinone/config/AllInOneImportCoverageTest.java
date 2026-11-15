package com.gzc.just.play.last.war.allinone.config;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.data.jdbc.JdbcRepositoriesAutoConfiguration;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Import;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Repository;
import org.springframework.stereotype.Service;

import com.gzc.just.play.last.war.allinone.AllInOneApplication;

/**
 * 8.2c-8b-1d-1 / 1d-2 显式 {@code @Import} 清单覆盖度与 {@code @ComponentScan} 收窄门禁。
 *
 * <p>注意：{@code all-in-one} 的 surefire 硬编码 {@code skipTests=true}，本门禁默认不随
 * 全量 {@code mvn test} 执行，只作编译期与文档约束；运行时注册链由每批 all-in-one 启动实证兜底。
 */
class AllInOneImportCoverageTest {

    /** 收窄后仍须由 @Import 清单显式注册的类（1d-1 的 27 个 + 1d-2 补的 2 个 StatusRepository）。 */
    private static final String[] BATCH_1D1 = {
        "com.gzc.just.play.last.war.centralserver.cache.CacheManager",
        "com.gzc.just.play.last.war.centralserver.cache.CaffeineStatusCache",
        "com.gzc.just.play.last.war.centralserver.cache.RedisStatusCache",
        "com.gzc.just.play.last.war.centralserver.config.MapLogicCfgManager",
        "com.gzc.just.play.last.war.centralserver.config.MatchAiFillWaitConfig",
        "com.gzc.just.play.last.war.centralserver.config.cs.CsCfgFanoutService",
        "com.gzc.just.play.last.war.centralserver.config.cs.CsCfgManager",
        "com.gzc.just.play.last.war.centralserver.config.cs.CsSkillCfgManager",
        "com.gzc.just.play.last.war.centralserver.config.cs.CsUserCfgManager",
        "com.gzc.just.play.last.war.common.auth.InMemoryGateTokenService",
        "com.gzc.just.play.last.war.common.auth.RedisGateTokenService",
        "com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec",
        "com.gzc.just.play.last.war.common.connection.SharedServerConnectionEventLoopGroup",
        "com.gzc.just.play.last.war.common.di.CommonDeserializerConfigContribution",
        "com.gzc.just.play.last.war.common.heartbeat.GsToCsHeartbeatHandler",
        "com.gzc.just.play.last.war.common.heartbeat.GsToSsHeartbeatHandler",
        "com.gzc.just.play.last.war.common.heartbeat.SsToCsHeartbeatHandler",
        "com.gzc.just.play.last.war.common.inventory.InventoryManager",
        "com.gzc.just.play.last.war.common.quest.QuestManager",
        "com.gzc.just.play.last.war.common.registry.nacos.NacosServiceDiscovery",
        "com.gzc.just.play.last.war.common.registry.nacos.NacosServiceRegistry",
        "com.gzc.just.play.last.war.common.service.GameService",
        "com.gzc.just.play.last.war.common.service.MessageService",
        "com.gzc.just.play.last.war.common.service.ServerRegistryService",
        "com.gzc.just.play.last.war.sceneserver.bootstrap.SceneProcessConfig",
        "com.gzc.just.play.last.war.sceneserver.connection.SceneCfgSyncService",
        "com.gzc.just.play.last.war.sceneserver.connection.SceneServerConnector",
        "com.gzc.just.play.last.war.centralserver.repository.JdbcStatusRepository",
        "com.gzc.just.play.last.war.centralserver.repository.JpaStatusRepository"
    };

    @Test
    @DisplayName("1d-2：@Import 清单 SHALL 覆盖全部 29 个补齐类且共 78 项")
    void importShallCoverBatch1d1() {
        Import annotation = AllInOneImportConfiguration.class.getAnnotation(Import.class);
        Set<String> imported = Arrays.stream(annotation.value())
            .map(Class::getName)
            .collect(Collectors.toSet());
        assertEquals(78, annotation.value().length, "@Import 清单应为 78 项");
        for (String fq : BATCH_1D1) {
            assertTrue(imported.contains(fq), fq + " 未在 @Import 清单中");
        }
    }

    @Test
    @DisplayName("1d-2：29 个补齐类 SHALL 保留类级构造型注解（不清注解、条件语义不丢）")
    void batchClassesShallKeepStereotypes() {
        for (String fq : BATCH_1D1) {
            Class<?> cls;
            try {
                cls = Class.forName(fq);
            } catch (ClassNotFoundException e) {
                throw new AssertionError(fq + " 不可加载", e);
            }
            boolean hasStereotype = cls.isAnnotationPresent(Component.class)
                || cls.isAnnotationPresent(Service.class)
                || cls.isAnnotationPresent(Repository.class);
            assertTrue(hasStereotype, fq + " 的构造型注解被清除");
        }
    }

    @Test
    @DisplayName("1d-2 语义锁：AutoConfiguration SHALL NOT 被显式 @Import（必须是 spring.factories 自动装配）")
    void autoConfigurationShallNotBeImported() {
        Import annotation = AllInOneImportConfiguration.class.getAnnotation(Import.class);
        for (Class<?> cls : annotation.value()) {
            assertFalse(cls.getName().equals(
                "com.gzc.just.play.last.war.common.share.config.AutoConfiguration"),
                "AutoConfiguration 显式 @Import 会破坏 DeferredImport 时序，导致 developmentConfig 双 bean");
        }
    }
    @Test
    @DisplayName("1d-2 语义锁：JdbcRepositoriesAutoConfiguration SHALL 被显式排除（项目不用 Spring Data JDBC）")
    void jdbcRepositoriesShallBeExcluded() {
        SpringBootApplication annotation = AllInOneApplication.class.getAnnotation(SpringBootApplication.class);
        assertNotNull(annotation);
        assertTrue(Arrays.asList(annotation.exclude()).contains(JdbcRepositoriesAutoConfiguration.class),
            "收窄后该自动配置会被激活并为 SQLite 解析 Dialect 失败，SHALL 显式排除");
    }
    @Test
    @DisplayName("1d-2：@ComponentScan SHALL 只扫 allinone 启动壳单包")
    void componentScanShallOnlyCoverAllInOne() {
        ComponentScan scan = AllInOneApplication.class.getAnnotation(ComponentScan.class);
        assertNotNull(scan, "AllInOneApplication SHALL 显式声明 @ComponentScan 以便门禁断言");
        assertArrayEquals(new String[] {"com.gzc.just.play.last.war.allinone"}, scan.basePackages(),
            "@ComponentScan SHALL NOT 扫描任何业务包");
    }

    @Test
    @DisplayName("1d-2：2 个 @Profile 互斥的 StatusRepository 实现类 SHALL 保留 @Repository 与 @Profile")
    void statusRepositoriesShallKeepProfile() {
        for (String fq : List.of(
            "com.gzc.just.play.last.war.centralserver.repository.JdbcStatusRepository",
            "com.gzc.just.play.last.war.centralserver.repository.JpaStatusRepository")) {
            Class<?> cls;
            try {
                cls = Class.forName(fq);
            } catch (ClassNotFoundException e) {
                throw new AssertionError(fq + " 不可加载", e);
            }
            assertTrue(cls.isAnnotationPresent(Repository.class), fq + " 的 @Repository 被清除");
            assertTrue(cls.isAnnotationPresent(org.springframework.context.annotation.Profile.class),
                fq + " 的 @Profile 被清除（互斥语义会丢失）");
        }
    }
}
