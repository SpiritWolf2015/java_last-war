package com.gzc.just.play.last.war.centralserver;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

import java.util.function.Consumer;

import com.gzc.just.play.last.war.centralserver.global.DispatchCommandSink;
import com.gzc.just.play.last.war.common.connection.ServerConnectionManager;

/** 连接状态回调的测试辅助：让具名回调与命令回投在测试线程即时执行，保持同步语义。 */
public final class ConnectionCallbackTestSupport {

    private ConnectionCallbackTestSupport() {
    }

    /** 让 trySendMsg 的回调立即收到指定结果。 */
    public static void answerTrySendMsg(ServerConnectionManager manager, boolean result) {
        doAnswer(inv -> {
            Consumer<Boolean> callback = inv.getArgument(3);
            callback.accept(result);
            return null;
        }).when(manager).trySendMsg(any(), anyInt(), any(), any());
    }

    /** 让 queryServerConfig 的回调立即收到指定结果，并配套接通建战后续的 ssId 查询。 */
    public static void answerServerConfig(ServerConnectionManager manager, boolean ready) {
        doAnswer(inv -> {
            Consumer<Boolean> callback = inv.getArgument(1);
            callback.accept(ready);
            return null;
        }).when(manager).queryServerConfig(any(), any());
        doAnswer(inv -> {
            Consumer<io.netty.channel.Channel> callback = inv.getArgument(1);
            callback.accept(null);
            return null;
        }).when(manager).queryConnection(any(), any());
    }

    /** 构造即时执行回投命令体的进程全局 actor 命令通道。 */
    public static DispatchCommandSink immediateDispatchSink() {
        DispatchCommandSink sink = mock(DispatchCommandSink.class);
        doAnswer(inv -> {
            ((Runnable) inv.getArgument(1)).run();
            return null;
        }).when(sink).accept(any(), any());
        return sink;
    }
}
