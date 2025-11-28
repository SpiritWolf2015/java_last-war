package com.gzc.just.play.last.war.common.share.test;

import com.gzc.just.play.last.war.common.share.data.DataAccessService;
import com.gzc.just.play.last.war.common.share.cache.UnifiedCacheService;
import com.gzc.just.play.last.war.common.share.util.EnvironmentUtils;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import static org.junit.jupiter.api.Assertions.*;

/**
 * All-in-One开发模式集成测试
 * 验证开发环境下的单进程调试功能
 */
@SpringBootTest
@ActiveProfiles("dev-all-in-one")
@TestPropertySource(locations = "classpath:application-dev-all-in-one.yml")
public class AllInOneIntegrationTest {

    @Autowired
    private DataAccessService dataAccessService;

    @Autowired
    private UnifiedCacheService cacheService;

    @Autowired
    private Environment environment;

    @Test
    public void testEnvironmentDetection() {
        // 验证环境检测
        assertTrue(EnvironmentUtils.isDevelopment(environment), "应该检测到开发模式");
        assertFalse(EnvironmentUtils.isProduction(environment), "不应该检测到生产模式");
    }

    @Test
    public void testDataAccessService() {
        // 验证数据访问服务
        assertNotNull(dataAccessService, "数据访问服务应该被注入");
        
        // 测试基本CRUD操作
        TestEntity entity = new TestEntity("test", "测试数据");
        TestEntity saved = dataAccessService.save(entity);
        assertNotNull(saved.getId(), "保存后应该生成ID");
        
        java.util.Optional<TestEntity> foundOptional = dataAccessService.findById(TestEntity.class, saved.getId());
        assertTrue(foundOptional.isPresent(), "应该能找到保存的实体");
        TestEntity found = foundOptional.get();
        assertEquals("test", found.getName(), "名称应该匹配");
        
        dataAccessService.delete(found);
        java.util.Optional<TestEntity> deletedOptional = dataAccessService.findById(TestEntity.class, saved.getId());
        assertFalse(deletedOptional.isPresent(), "删除后应该找不到实体");
    }

    @Test
    public void testCacheService() {
        // 验证缓存服务
        assertNotNull(cacheService, "缓存服务应该被注入");
        
        // 测试缓存操作
        String key = "test:cache:key";
        String value = "test cache value";
        
        cacheService.set(key, value, java.time.Duration.ofMinutes(5));
        String cachedValue = cacheService.get(key, String.class);
        assertEquals(value, cachedValue, "缓存值应该匹配");
        
        cacheService.delete(key);
        String afterDelete = cacheService.get(key, String.class);
        assertNull(afterDelete, "删除后应该获取不到缓存");
    }

    @Test
    public void testServiceIntegration() {
        // 测试服务集成
        String testKey = "integration:test";
        TestEntity entity = new TestEntity("integration", "集成测试");
        
        // 数据层操作
        TestEntity saved = dataAccessService.save(entity);
        
        // 缓存层操作
        cacheService.set(testKey, saved, java.time.Duration.ofMinutes(10));
        
        // 验证缓存命中
        TestEntity cached = cacheService.get(testKey, TestEntity.class);
        assertNotNull(cached, "缓存应该命中");
        assertEquals(saved.getId(), cached.getId(), "缓存ID应该匹配");
        
        // 清理
        cacheService.delete(testKey);
        dataAccessService.delete(saved);
    }

    @Test
    public void testPerformance() {
        // 性能测试 - 验证开发环境下的响应速度
        long startTime = System.currentTimeMillis();
        
        // 执行100次操作
        for (int i = 0; i < 100; i++) {
            String key = "perf:test:" + i;
            cacheService.set(key, "value" + i, java.time.Duration.ofSeconds(30));
            String value = cacheService.get(key, String.class);
            assertEquals("value" + i, value);
        }
        
        long endTime = System.currentTimeMillis();
        long duration = endTime - startTime;
        
        // 验证性能（开发环境应该足够快）
        assertTrue(duration < 1000, "100次缓存操作应该在1秒内完成，实际耗时: " + duration + "ms");
    }

    /**
     * 测试实体类
     */
    public static class TestEntity {
        private Long id;
        private String name;
        private String data;
        
        public TestEntity() {}
        
        public TestEntity(String name, String data) {
            this.name = name;
            this.data = data;
        }
        
        // getters and setters
        public Long getId() { return id; }
        public void setId(Long id) { this.id = id; }
        public String getName() { return name; }
        public void setName(String name) { this.name = name; }
        public String getData() { return data; }
        public void setData(String data) { this.data = data; }
    }
}