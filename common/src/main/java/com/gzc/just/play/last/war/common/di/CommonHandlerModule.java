package com.gzc.just.play.last.war.common.di;

import dagger.Module;
import dagger.Provides;
import dagger.multibindings.IntoSet;

import com.gzc.just.play.last.war.common.handler.SimpleMessageHandler;
import com.gzc.just.play.last.war.common.heartbeat.GsToCsHeartbeatHandler;
import com.gzc.just.play.last.war.common.heartbeat.GsToSsHeartbeatHandler;
import com.gzc.just.play.last.war.common.heartbeat.SsToCsHeartbeatHandler;

/**
 * common 自带心跳处理器的显式集合绑定模板。
 *
 * <p>展示「图提供显式集合」的落地形态：每个处理器一条 {@code @IntoSet} 绑定，
 * 由 Dagger 在编译期校验集合完整性，SHALL NOT 依赖运行时容器扫描。
 * 批次 8 各模块接入编译期图时按此模板铺开各自的处理器集合。
 */
@Module
public final class CommonHandlerModule {

    private CommonHandlerModule() {
    }

    @Provides
    @IntoSet
    static SimpleMessageHandler provideGsToCsHeartbeatHandler() {
        return new GsToCsHeartbeatHandler();
    }

    @Provides
    @IntoSet
    static SimpleMessageHandler provideGsToSsHeartbeatHandler() {
        return new GsToSsHeartbeatHandler();
    }

    @Provides
    @IntoSet
    static SimpleMessageHandler provideSsToCsHeartbeatHandler() {
        return new SsToCsHeartbeatHandler();
    }
}
