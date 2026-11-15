package com.gzc.just.play.last.war.allinone.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;

/**
 * 8.2c-8b-1d-1 显式 {@code @Import} 清单覆盖度门禁。
 *
 * <p>注意：{@code all-in-one} 的 surefire 硬编码 {@code skipTests=true}，本门禁默认不随
 * 全量 {@code mvn test} 执行，只作编译期与文档约束；运行时注册链由每批 all-in-one 启动实证兜底。
 */
class AllInOneImportCoverageTest {

    /** 1d-1 按类显式导入、收窄后仍须注册的 27 个类。 */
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
        "com.gzc.just.play.last.war.sceneserver.connection.SceneServerConnector"
    };

    @Test
    @DisplayName("1d-1：@Import 清单 SHALL 覆盖本批 27 个类且共 77 项")
    void importShallCoverBatch1d1() {
        Import annotation = AllInOneImportConfiguration.class.getAnnotation(Import.class);
        Set<String> imported = Arrays.stream(annotation.value())
            .map(Class::getName)
            .collect(Collectors.toSet());
        assertEquals(77, annotation.value().length, "@Import 清单应为 77 项");
        for (String fq : BATCH_1D1) {
            assertTrue(imported.contains(fq), fq + " 未在 @Import 清单中");
        }
    }

    @Test
    @DisplayName("1d-1：27 个类 SHALL 保留类级构造型注解（不清注解、条件语义不丢）")
    void batchClassesShallKeepStereotypes() {
        for (String fq : BATCH_1D1) {
            Class<?> cls;
            try {
                cls = Class.forName(fq);
            } catch (ClassNotFoundException e) {
                throw new AssertionError(fq + " 不可加载", e);
            }
            boolean hasStereotype = cls.isAnnotationPresent(Component.class)
                || cls.isAnnotationPresent(Service.class);
            assertTrue(hasStereotype, fq + " 的构造型注解被清除");
        }
    }
}
