package com.gzc.just.play.last.war.common.di;

import java.util.Set;

import dagger.Component;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;

/**
 * common 进程级显式集合组件：编译期装配模板，供各模块批次 8 接入时参照。
 *
 * <p>组件只暴露处理器集合，SHALL NOT 提供跨服全局反查入口。
 */
@Component(modules = CommonHandlerModule.class)
public interface CommonHandlerComponent {

    /**
     * 查询由图显式提供的处理器集合。
     *
     * @return 心跳处理器集合
     */
    Set<SimpleMessageHandler> handlers();
}
