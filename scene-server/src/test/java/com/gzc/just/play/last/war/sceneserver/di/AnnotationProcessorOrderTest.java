package com.gzc.just.play.last.war.sceneserver.di;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.Component;
import dagger.Module;
import dagger.Provides;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 注解处理器（APT）顺序守卫。
 *
 * <p>背景：`maven-compiler-plugin` 的 `annotationProcessorPaths` 一旦显式声明，
 * 就会覆盖 classpath 上的处理器，且**按声明顺序依次执行**。本项目同时用 lombok 与 dagger-compiler，
 * 必须保证 lombok 在前：lombok 负责生成构造器 / 访问器，dagger-compiler 只读 AST 并生成新代码、
 * 不会回头补已错过的注解。顺序颠倒时，下方 {@link LombokInjectedService} 这类
 * 「构造器由 lombok 生成并带 {@code @Inject}」的写法会直接编译失败。
 *
 * <p>因此本测试不是业务逻辑测试，而是**构建配置回归守卫**：
 * 一旦有人调整 `scene-server/pom.xml` 里 `annotationProcessorPaths` 的顺序，这里会立刻编译失败。
 */
@DisplayName("APT 顺序守卫：lombok 必须先于 dagger-compiler")
class AnnotationProcessorOrderTest {

    /** lombok {@code @Data}：getter 由 lombok 生成。 */
    @Data
    static class SmokeConfig {

        private final int tickIntervalMs;
    }

    /** 手写 {@code @Inject} 构造器：dagger 直接可见，作为基线用例。 */
    static class ExplicitService {

        private final SmokeConfig config;

        @Inject
        ExplicitService(SmokeConfig config) {
            this.config = config;
        }

        int getTickIntervalMs() {
            return config.getTickIntervalMs();
        }
    }

    /**
     * 构造器由 lombok 生成并带 {@code @Inject}。
     *
     * <p>这是顺序敏感的核心用例：只有 lombok 先生成带注解的构造器、dagger-compiler 之后再扫描，
     * 才能把它识别为注入点。
     */
    @RequiredArgsConstructor(onConstructor_ = @Inject)
    static class LombokInjectedService {

        private final ExplicitService delegate;

        int getTickIntervalMs() {
            return delegate.getTickIntervalMs();
        }
    }

    @Module
    static final class SmokeModule {

        @Provides
        @Singleton
        SmokeConfig provideConfig() {
            return new SmokeConfig(50);
        }
    }

    @Singleton
    @Component(modules = SmokeModule.class)
    interface SmokeComponent {

        LombokInjectedService service();
    }

    @Test
    @DisplayName("lombok 生成的 @Inject 构造器应能被 dagger 识别并完成装配")
    void lombokGeneratedInjectConstructorShouldBeVisibleToDagger() {
        SmokeComponent component = DaggerAnnotationProcessorOrderTest_SmokeComponent.create();

        LombokInjectedService service = component.service();
        assertNotNull(service);
        assertEquals(50, service.getTickIntervalMs(), "应逐层注入到最内层配置");
    }
}
