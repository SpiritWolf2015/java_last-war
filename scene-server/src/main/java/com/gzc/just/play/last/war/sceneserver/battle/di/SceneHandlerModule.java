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
 * <p>33 个 handler 中 30 个带 {@code @Autowired} 依赖，依赖对象仍是 Spring 业务 bean；
 * 故由启动壳以 {@code @BindsInstance} 把集合传入图，再以 {@code @ElementsIntoSet} 贡献，
 * SHALL NOT 在依赖迁进图之前用 {@code new} 硬构造。8.2d-2 清注解后 SHALL 改为逐条 {@code @IntoSet}。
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
