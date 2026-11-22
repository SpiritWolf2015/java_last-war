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
 * <p>handler 仍由 Spring 构造并带 {@code @Autowired} 依赖，故由启动壳以 {@code @BindsInstance}
 * 把集合传入图，再以 {@code @ElementsIntoSet} 贡献；8.2d-2 清注解后 SHALL 改为由图逐条
 * {@code @IntoSet} 构造。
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
