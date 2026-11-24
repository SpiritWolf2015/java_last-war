package com.gzc.just.play.last.war.centralserver.di;

import java.util.List;
import java.util.Set;

import dagger.Module;
import dagger.Provides;
import dagger.multibindings.ElementsIntoSet;

import com.gzc.just.play.last.war.common.annotation.Nullable;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;

/**
 * 中心服处理器集合的编译期接入（8.2b-2b 过渡态）。
 *
 * <p>handler 由启动壳以显式集合构造，经 {@code @BindsInstance} 把集合传入图，再以
 * {@code @ElementsIntoSet} 贡献；SHALL NOT 依赖运行时容器扫描，SHALL NOT 在模块内
 * 用 {@code new} 硬构造带依赖的 handler。
 */
@Module
public final class CentralHandlerModule {

    private CentralHandlerModule() {
    }

    @Provides
    @ElementsIntoSet
    static Set<SimpleMessageHandler> provideHandlers(@Nullable List<SimpleMessageHandler> handlers) {
        return handlers == null ? Set.of() : Set.copyOf(handlers);
    }
}
