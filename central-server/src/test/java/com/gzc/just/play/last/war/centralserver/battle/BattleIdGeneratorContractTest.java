package com.gzc.just.play.last.war.centralserver.battle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;

/**
 * change align-battle-id-generator-single-owner 的 S1 / S2 / S3 语义锁。
 *
 * <p>真红破坏点：删除 {@code implements ProcessService}、恢复原子字段、
 * 或删除 {@code @Provides provideBattleIdGenerator} 时对应验收项 SHALL FAIL。</p>
 */
@DisplayName("align-battle-id-generator-single-owner S1/S2：契约、图覆盖与单线程归属")
class BattleIdGeneratorContractTest {

    private static final String SRC = "src/main/java/com/gzc/just/play/last/war/centralserver/";

    @Test
    @DisplayName("S1 发号器 SHALL 恰好实现 ProcessService 且由 @Provides 覆盖")
    void s1_generatorShallDeclareProcessServiceAndBeCovered() throws IOException {
        Class<?>[] contracts = BattleIdGenerator.class.getInterfaces();
        assertEquals(1, contracts.length, "SHALL 恰好实现一个作用域契约");
        assertEquals(ProcessService.class, contracts[0], "进程级单例 SHALL 实现 ProcessService");

        String module = read(SRC + "di/CentralSingletonModule.java");
        assertTrue(module.contains("provideBattleIdGenerator(BattleManager"),
            "覆盖率门禁 SHALL 由 @Provides 构造点捕获发号器，SHALL NOT 靠 allowlist 放行");
        assertTrue(module.contains("battleManager.getBattleIdGenerator()"),
            "@Provides SHALL 转发同一实例，SHALL NOT 新建第二套发号器");
    }

    @Test
    @DisplayName("S2 发号器 SHALL NOT 引入并发保护 API，且发号严格递增")
    void s2_generatorShallNotUseConcurrencyApis() throws IOException {
        String src = read(SRC + "battle/BattleIdGenerator.java");
        assertFalse(src.contains("java.util.concurrent"), "SHALL NOT 引入并发包");
        assertFalse(src.contains("Atomic"), "SHALL NOT 引入原子类");
        assertFalse(src.contains("synchronized"), "SHALL NOT 引入监视器锁");
        assertFalse(src.contains("volatile"), "SHALL NOT 引入可见性修饰");
        assertFalse(src.contains("ReentrantLock"), "SHALL NOT 引入显式锁");
        assertFalse(src.contains("compareAndSet"), "raiseTo SHALL NOT 含 CAS 循环");

        BattleIdGenerator generator = new BattleIdGenerator();
        for (int i = 1; i <= 1600; i++) {
            assertEquals((long) i, generator.next(), "单线程归属下前自增 SHALL 严格递增");
        }
        assertEquals(1600L, generator.current());
        generator.raiseTo(5000L);
        assertEquals(5000L, generator.current(), "raiseTo SHALL 抬升到上报值");
        generator.raiseTo(3000L);
        assertEquals(5000L, generator.current(), "raiseTo SHALL 只升不降");
        assertEquals(5001L, generator.next(), "续号后 SHALL 大于上报值");
    }

    private static String read(String rel) throws IOException {
        Path direct = Path.of(rel);
        if (Files.exists(direct)) {
            return Files.readString(direct, StandardCharsets.UTF_8);
        }
        return Files.readString(Path.of("central-server").resolve(rel), StandardCharsets.UTF_8);
    }
}
