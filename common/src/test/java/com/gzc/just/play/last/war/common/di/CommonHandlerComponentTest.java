package com.gzc.just.play.last.war.common.di;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;

/**
 * 显式集合模板的静态门禁：Dagger 编译期校验绑定完整性，运行期断言集合恰为 common 三个心跳处理器。
 */
@DisplayName("CommonHandlerComponent：图提供显式处理器集合模板")
class CommonHandlerComponentTest {

    @Test
    @DisplayName("由图提供的集合 SHALL 恰含三个心跳处理器且无重复")
    void graphShouldProvideExactlyThreeHeartbeatHandlers() {
        Set<SimpleMessageHandler> handlers = DaggerCommonHandlerComponent.create().handlers();

        assertNotNull(handlers);
        assertEquals(3, handlers.size(), "显式集合 SHALL 恰好 3 个处理器");
        Set<String> names = handlers.stream()
            .map(handler -> handler.getClass().getSimpleName())
            .collect(Collectors.toSet());
        assertEquals(Set.of("GsToCsHeartbeatHandler", "GsToSsHeartbeatHandler", "SsToCsHeartbeatHandler"), names);
    }
}
