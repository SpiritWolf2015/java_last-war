package com.gzc.just.play.last.war.sceneserver.battle.di;

import java.util.List;
import java.util.Set;

import dagger.Module;
import dagger.Provides;
import dagger.multibindings.ElementsIntoSet;

import com.gzc.just.play.last.war.common.annotation.Nullable;
import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;

/**
 * 场景服处理器集合的编译期接入（8.2b-2b 过渡态）。
 *
 * <p>33 个 handler 由启动壳以显式集合构造，经 {@code @BindsInstance} 把集合传入图，
 * 再以 {@code @ElementsIntoSet} 贡献；SHALL NOT 依赖运行时容器扫描，
 * SHALL NOT 在依赖迁进图之前用 {@code new} 硬构造。
 */
@Module
public final class SceneHandlerModule {

    private SceneHandlerModule() {
    }

    @Provides
    @ElementsIntoSet
    static Set<SimpleMessageHandler> provideHandlers(@Nullable List<SimpleMessageHandler> handlers) {
        return handlers == null ? Set.of() : Set.copyOf(handlers);
    }
}
