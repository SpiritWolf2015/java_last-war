package com.gzc.just.play.last.war.centralserver.layer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.centralserver.bootstrap.CentralProcessGraphEntry;
import com.gzc.just.play.last.war.centralserver.config.CentralServerDeserializerConfig;
import com.gzc.just.play.last.war.common.di.DeserializerConfigContribution;
import com.gzc.just.play.last.war.common.layer.process.ProcessController;
import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.common.layer.process.ProcessPojo;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.common.layer.tcpsession.TcpSessionController;
import com.gzc.just.play.last.war.common.layer.tcpsession.TcpSessionDao;
import com.gzc.just.play.last.war.common.layer.tcpsession.TcpSessionPojo;
import com.gzc.just.play.last.war.common.layer.tcpsession.TcpSessionService;

/**
 * CentralServer 进程级 / TCP 会话四层契约静态门禁（与 scene-server 的 ProcessLayerContractTest 同构）。
 *
 * <p>扫描 common 与 centralserver 包，声明契约即自动纳入，SHALL NOT 手工登记；校验形态、唯一、互斥、单向四项。
 */
@DisplayName("CentralServer：进程级 / TCP 会话四层契约静态门禁")
class CentralServerLayerContractTest {

    private static final List<Class<?>> PROCESS_CONTRACTS = List.of(
        ProcessController.class, ProcessService.class, ProcessDao.class, ProcessPojo.class);

    private static final List<Class<?>> TCP_SESSION_CONTRACTS = List.of(
        TcpSessionController.class, TcpSessionService.class, TcpSessionDao.class, TcpSessionPojo.class);

    private static final List<Class<?>> ALL_CONTRACTS = List.of(
        ProcessController.class, ProcessService.class, ProcessDao.class, ProcessPojo.class,
        TcpSessionController.class, TcpSessionService.class, TcpSessionDao.class, TcpSessionPojo.class);

    /** 层次序号：controller=0 / service=1 / dao=2 / pojo=3，序号越小越上层。 */
    private static final Map<Class<?>, Integer> RANK = Map.of(
        ProcessController.class, 0, ProcessService.class, 1, ProcessDao.class, 2, ProcessPojo.class, 3,
        TcpSessionController.class, 0, TcpSessionService.class, 1, TcpSessionDao.class, 2, TcpSessionPojo.class, 3);

    private static final List<Class<?>> IMPLEMENTATIONS = initImplementations();

    private static List<Class<?>> initImplementations() {
        List<Class<?>> result = new ArrayList<>();
        for (Class<?> cls : scanClasses()) {
            if (cls.isInterface() || !Modifier.isPublic(cls.getModifiers())) {
                continue;
            }
            if (ALL_CONTRACTS.stream().anyMatch(contract -> contract.isAssignableFrom(cls))) {
                result.add(cls);
            }
        }
        return result;
    }

    /** 扫描 common 与 centralserver 包下全部顶层类（纯 JDK，跳过内部类）。 */
    private static List<Class<?>> scanClasses() {
        ClassLoader loader = CentralServerLayerContractTest.class.getClassLoader();
        List<Class<?>> result = new ArrayList<>();
        for (String pkg : List.of("com.gzc.just.play.last.war.common",
            "com.gzc.just.play.last.war.centralserver")) {
            String path = pkg.replace('.', '/');
            try {
                for (URL root : Collections.list(loader.getResources(path))) {
                    if (!"file".equals(root.getProtocol())) {
                        continue;
                    }
                    Path dir = Paths.get(root.toURI());
                    try (Stream<Path> walk = Files.walk(dir)) {
                        for (Path file : walk.filter(p -> p.toString().endsWith(".class")).toList()) {
                            String relative = dir.relativize(file).toString();
                            String name = relative.substring(0, relative.length() - ".class".length())
                                .replace(File.separatorChar, '.');
                            if (name.contains("$")) {
                                continue;
                            }
                            try {
                                result.add(Class.forName(pkg + "." + name, false, loader));
                            } catch (ClassNotFoundException | LinkageError e) {
                                // 依赖缺失的类未声明契约，不参与检查
                            }
                        }
                    }
                }
            } catch (Exception e) {
                throw new IllegalStateException("Failed to scan layer classes", e);
            }
        }
        return result;
    }

    @Test
    @DisplayName("八个契约 SHALL 是空标记接口且互不继承")
    void contractsAreEmptyMarkers() {
        assertFalse(IMPLEMENTATIONS.isEmpty(), "扫描应至少发现一个契约实现类");
        for (Class<?> contract : ALL_CONTRACTS) {
            assertTrue(contract.isInterface(), contract.getName());
            assertEquals(0, contract.getDeclaredMethods().length, contract.getName());
            assertEquals(0, contract.getDeclaredFields().length, contract.getName());
            assertEquals(0, contract.getInterfaces().length, contract.getName());
        }
    }

    @Test
    @DisplayName("实现类 SHALL 恰好声明一个层次契约")
    void everyImplementationDeclaresExactlyOneContract() {
        for (Class<?> cls : IMPLEMENTATIONS) {
            long declared = ALL_CONTRACTS.stream()
                .filter(contract -> contract.isAssignableFrom(cls)).count();
            assertEquals(1, declared, cls.getName() + " must declare exactly one layer contract");
        }
    }

    @Test
    @DisplayName("进程级与 TCP 会话契约 SHALL NOT 混用在同一实现类上")
    void scopesAreNotMixed() {
        for (Class<?> cls : IMPLEMENTATIONS) {
            boolean process = PROCESS_CONTRACTS.stream().anyMatch(c -> c.isAssignableFrom(cls));
            boolean tcpSession = TCP_SESSION_CONTRACTS.stream().anyMatch(c -> c.isAssignableFrom(cls));
            assertFalse(process && tcpSession, cls.getName() + " must not mix contract families");
        }
    }

    @Test
    @DisplayName("层间依赖 SHALL 单向 controller -> service -> dao -> pojo")
    void dependenciesAreOneWay() {
        for (Class<?> cls : IMPLEMENTATIONS) {
            assertNoUpperLayerTypes(cls, rankOf(cls));
        }
    }

    private static int rankOf(Class<?> cls) {
        for (Map.Entry<Class<?>, Integer> entry : RANK.entrySet()) {
            if (entry.getKey().isAssignableFrom(cls)) {
                return entry.getValue();
            }
        }
        throw new IllegalStateException("No contract rank for " + cls.getName());
    }

    private static void assertNoUpperLayerTypes(Class<?> cls, int rank) {
        for (Field field : cls.getDeclaredFields()) {
            assertNotUpperLayer(cls, "field " + field.getName(), field.getType(), rank);
        }
        for (Constructor<?> ctor : cls.getDeclaredConstructors()) {
            for (Class<?> parameter : ctor.getParameterTypes()) {
                assertNotUpperLayer(cls, "ctor param", parameter, rank);
            }
        }
        for (Method method : cls.getDeclaredMethods()) {
            assertNotUpperLayer(cls, "method " + method.getName() + " return", method.getReturnType(), rank);
            for (Class<?> parameter : method.getParameterTypes()) {
                assertNotUpperLayer(cls, "method " + method.getName() + " param", parameter, rank);
            }
        }
    }

    private static void assertNotUpperLayer(Class<?> cls, String where, Class<?> type, int rank) {
        for (Map.Entry<Class<?>, Integer> entry : RANK.entrySet()) {
            if (entry.getValue() < rank && entry.getKey().isAssignableFrom(type)) {
                fail(cls.getName() + " " + where + " depends on upper layer "
                    + entry.getKey().getSimpleName());
            }
        }
    }

    @Test
    @DisplayName("8.2d-2-4c：本服 DeserializerConfig SHALL NOT 带 @Component，entry SHALL 提供 contribution")
    void deserializerConfigShallBeContributedExplicitly() {
        assertNull(CentralServerDeserializerConfig.class.getAnnotation(Component.class),
            "CentralServerDeserializerConfig still @Component");
        assertTrue(DeserializerConfigContribution.class.isAssignableFrom(CentralProcessGraphEntry.class),
            "CentralProcessGraphEntry must implement DeserializerConfigContribution");
        assertNull(CentralProcessGraphEntry.class.getAnnotation(Component.class),
            "CentralProcessGraphEntry still @Component");
    }
}
