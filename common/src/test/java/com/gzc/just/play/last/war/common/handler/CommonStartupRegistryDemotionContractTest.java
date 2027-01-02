package com.gzc.just.play.last.war.common.handler;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 3 张装配期注册表容器降级与基线销项的源码语义锁。
 *
 * <p>锁定 change demote-common-startup-registries 的 S1（普通 HashMap 且基线销项）、
 * S2（写只发生在启动装配期）与 S3（门禁与其余基线保持只减不增形态）。
 */
@DisplayName("common 装配期注册表降级：源码语义锁")
class CommonStartupRegistryDemotionContractTest {

    private static final String MAIN = "common/src/main/java/com/gzc/just/play/last/war/common/";
    private static final String ROUTER = MAIN + "handler/ThreadedMessageRouter.java";
    private static final String REGISTRY = MAIN + "serializer/MessageDeserializerRegistry.java";
    private static final String INSTANCE = MAIN + "distributed/ServiceInstance.java";
    private static final String NETTY_SERVER = MAIN + "handler/VirtualThreadNettyServer.java";
    private static final String OWNERSHIP_GATE = "scripts/ci/check_thread_ownership_no_lock.py";
    private static final String OWNERSHIP_ALLOWLIST = "scripts/ci/thread_ownership_allowlist.txt";
    private static final String DISPATCH_ALLOWLIST = "scripts/ci/cross_thread_dispatch_allowlist.txt";
    private static final String SCOPE_ALLOWLIST = "scripts/ci/cross_scope_dependency_allowlist.txt";

    private static final String[] REGISTRIES = {ROUTER, REGISTRY, INSTANCE};

    @Test
    @DisplayName("S1 3 张注册表 SHALL 为 HashMap 且基线 SHALL 销 3 条")
    void s1_registriesShallBePlainHashMapsAndBaselineShrunk() throws IOException {
        for (int i = 0; i < REGISTRIES.length; i++) {
            String source = readRepo(REGISTRIES[i]);
            assertFalse(source.contains("ConcurrentHashMap"),
                REGISTRIES[i] + " SHALL NOT 残留 ConcurrentHashMap（真红：改回并发容器 SHALL FAIL）");
            assertFalse(source.contains("putIfAbsent"),
                REGISTRIES[i] + " SHALL NOT 残留 putIfAbsent");
            assertTrue(source.contains("HashMap"), REGISTRIES[i] + " SHALL 使用普通 HashMap");
        }
        String allowlist = readRepo(OWNERSHIP_ALLOWLIST);
        String[] keys = {"ThreadedMessageRouter.java|", "MessageDeserializerRegistry.java|",
            "ServiceInstance.java|"};
        for (int i = 0; i < keys.length; i++) {
            assertFalse(allowlist.contains("/" + keys[i]),
                keys[i] + " 的基线条目 SHALL 销项（真红：回添条目 SHALL FAIL）");
        }
        assertFalse(allowlist.contains("/MessageHandlerManager.java|"),
            "MessageHandlerManager 基线条目 SHALL 由契约作用域对齐批次销项");
        assertEqualsCount(allowlist, 16, "线程归属基线",
            "|process|", "|battle|", "|tcpsession|");
    }

    @Test
    @DisplayName("S2 注册表写入 SHALL 只发生在启动装配期")
    void s2_writesShallStayInStartupAssembly() throws IOException {
        String registry = readRepo(REGISTRY);
        assertTrue(registry.contains("REGISTRY.put(module, moduleDeserializers)"),
            "静态注册表模块表 SHALL 以 get + put 建表（真红：恢复 putIfAbsent SHALL FAIL）");
        assertFalse(registry.contains("putIfAbsent"), "静态注册表 SHALL NOT 使用 putIfAbsent");
        String netty = readRepo(NETTY_SERVER);
        assertTrue(netty.contains("serviceInstance.addMetadata(") && netty.contains("serviceRegistry.register("),
            "Nacos 注册链 SHALL 保留 addMetadata 与 register 调用");
        assertTrue(netty.indexOf("serviceRegistry.register(") > netty.lastIndexOf("serviceInstance.addMetadata("),
            "metadata 写入 SHALL 全部发生在 serviceRegistry.register 之前");
        String instance = readRepo(INSTANCE);
        assertTrue(instance.contains("public void addMetadata(")
            && instance.contains("public Map<String, String> getMetadata()"),
            "ServiceInstance 对外 API SHALL 逐字保留");
        assertTrue(readRepo(OWNERSHIP_GATE).contains("CONTRACT_SCOPE_CHANGED"),
            "契约作用域变更判据 SHALL 保留");
    }

    @Test
    @DisplayName("S3 门禁判据与其余基线 SHALL 保持只减不增形态")
    void s3_gatesAndBaselinesShallStayIntact() throws IOException {
        String gate = readRepo(OWNERSHIP_GATE);
        assertTrue(gate.contains("UNDECLARED_API"), "未登记并发 API SHALL 被拦下");
        assertTrue(gate.contains("\"STALE "), "STALE 强制销项判据 SHALL 保留");
        assertFalse(readRepo(SCOPE_ALLOWLIST).contains("BattleService|"),
            "BattleService 基线条目 SHALL 销项（真红：回添条目 SHALL FAIL）");
        assertEqualsCount(readRepo(DISPATCH_ALLOWLIST), 8, "投递基线",
            "|cross-thread|", "|framework|");
        assertEqualsCount(readRepo(OWNERSHIP_ALLOWLIST), 16, "线程归属基线",
            "|process|", "|battle|", "|tcpsession|");
    }

    private static void assertEqualsCount(String allowlist, int expected, String label, String... markers) {
        long count = 0;
        String[] lines = allowlist.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.trim().startsWith("#")) {
                continue;
            }
            for (int j = 0; j < markers.length; j++) {
                if (line.contains(markers[j])) {
                    count++;
                    break;
                }
            }
        }
        assertTrue(count == expected, label + " SHALL 为 " + expected + " 条，实测 " + count);
    }

    /** 读仓库内文本文件，兼容 surefire cwd 为项目根或模块目录两种情形。 */
    private static String readRepo(String pathFromRepoRoot) throws IOException {
        Path direct = Path.of(pathFromRepoRoot);
        if (Files.exists(direct)) {
            return Files.readString(direct, StandardCharsets.UTF_8);
        }
        Path fromModule = Path.of("..").resolve(pathFromRepoRoot);
        if (Files.exists(fromModule)) {
            return Files.readString(fromModule, StandardCharsets.UTF_8);
        }
        throw new IOException("Source not found: " + pathFromRepoRoot);
    }
}
