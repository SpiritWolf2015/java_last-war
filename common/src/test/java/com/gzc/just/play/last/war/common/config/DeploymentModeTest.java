package com.gzc.just.play.last.war.common.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.share.cache.impl.CaffeineCacheService;
import com.gzc.just.play.last.war.common.share.cache.impl.RedisCacheService;
import com.gzc.just.play.last.war.common.share.data.impl.MySQLDataAccessService;
import com.gzc.just.play.last.war.common.share.data.impl.SQLiteDataAccessService;

/** DeploymentModeFactory 的语义锁定测试（Scenario S2 / 真红 V2）。 */
@DisplayName("DeploymentModeFactory：部署形态显式选择与完整实现")
class DeploymentModeTest {

    private final DeploymentModeFactory factory = new DeploymentModeFactory(new ProcessConfigFactoryDao());

    /**
     * Scenario S2：ALL_IN_ONE 构造完整 SQLite + Caffeine 实现，无参数默认 ALL_IN_ONE。
     * 真红 V2：让工厂对 ALL_IN_ONE 返回 null 或走 CLUSTER 分支，本断言 MUST FAIL。
     */
    @Test
    void scenarioS2_allInOneConstructsFullImplementations() {
        assertEquals(DeploymentMode.ALL_IN_ONE, factory.resolveMode(new String[0]));
        assertEquals(DeploymentMode.ALL_IN_ONE,
            factory.resolveMode(new String[]{"--mode=ALL_IN_ONE"}));
        assertNotNull(factory.createDataAccess(DeploymentMode.ALL_IN_ONE));
        assertEquals(SQLiteDataAccessService.class,
            factory.createDataAccess(DeploymentMode.ALL_IN_ONE).getClass());
        assertEquals(CaffeineCacheService.class,
            factory.createCache(DeploymentMode.ALL_IN_ONE).getClass());
    }

    /** CLUSTER 形态 SHALL 构造完整 MySQL + Redis 实现，SHALL NOT 抛异常或返回 null（A4）。 */
    @Test
    void clusterConstructsFullImplementations() {
        assertEquals(DeploymentMode.CLUSTER,
            factory.resolveMode(new String[]{"--mode=CLUSTER"}));
        assertEquals(MySQLDataAccessService.class,
            factory.createDataAccess(DeploymentMode.CLUSTER).getClass());
        assertEquals(RedisCacheService.class,
            factory.createCache(DeploymentMode.CLUSTER).getClass());
    }

    /** 非法形态 SHALL 显式失败（A4：不静默降级到默认）。 */
    @Test
    void invalidModeFailsExplicitly() {
        assertThrows(IllegalArgumentException.class,
            () -> factory.resolveMode(new String[]{"--mode=BOGUS"}));
    }
}
