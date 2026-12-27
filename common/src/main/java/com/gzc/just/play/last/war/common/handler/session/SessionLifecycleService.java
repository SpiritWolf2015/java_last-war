package com.gzc.just.play.last.war.common.handler.session;

import java.util.Map;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.handler.FrameworkServerType;
import com.gzc.just.play.last.war.common.handler.ServerFrameworkStateSink;
import com.gzc.just.play.last.war.common.layer.tcpsession.TcpSessionService;
import com.gzc.just.play.last.war.common.scanner.MessageDeserializerScanner;

/**
 * TCP 会话生命周期编排：只在框架状态 owner 线程内执行，且只经 SessionTable 的
 * 类 DB 语句式增删改查入口访问状态，SHALL NOT 持有 pojo 或直接操作会话实例。
 */
public class SessionLifecycleService implements TcpSessionService, ServerFrameworkStateSink {

    private static final Logger LOGGER = LoggerFactory.getLogger(SessionLifecycleService.class);

    private final SessionTable table;

    private final FrameworkServerType serverType;

    private MessageDeserializerScanner deserializerScanner;

    /**
     * @param table 会话状态仓储
     * @param serverType 服务器类型
     */
    public SessionLifecycleService(SessionTable table, FrameworkServerType serverType) {
        this.table = table;
        this.serverType = serverType;
    }

    /** 装配期注入反序列化器只读注册表，SHALL NOT 在运行期改写。 */
    public void configureScanner(MessageDeserializerScanner scanner) {
        this.deserializerScanner = scanner;
    }

    @Override
    public long startSessionInOwnerThread(ChannelHandlerContext ctx) {
        return table.insertSession(ctx, deserializerScanner);
    }

    @Override
    public void stopSessionInOwnerThread(long sessionId) {
        table.deleteSession(sessionId);
    }

    @Override
    public void registerConnectionInOwnerThread(long sessionId, ChannelHandlerContext ctx) {
        table.updateConnection(sessionId, ctx);
    }

    @Override
    public boolean submitMessageInOwnerThread(long sessionId, int messageId, byte[] messageBytes) {
        return table.updateMessage(sessionId, messageId, messageBytes);
    }

    @Override
    public void stopAllSessionsInOwnerThread() {
        table.deleteAll();
        LOGGER.info("Stopped all sessions for server: {}", serverType.getName());
    }

    @Override
    public void shutdownInOwnerThread() {
        table.deleteAll();
        LOGGER.info("Shutdown VirtualThreadServerFramework for {}", serverType.getName());
    }

    @Override
    public int activeSessionCountInOwnerThread() {
        return table.querySessionCount();
    }

    @Override
    public int activeConnectionCountInOwnerThread() {
        return table.queryConnectionCount();
    }

    @Override
    public boolean isSessionActiveInOwnerThread(long sessionId) {
        return table.querySessionActive(sessionId);
    }

    @Override
    public ChannelHandlerContext connectionInOwnerThread(long sessionId) {
        return table.queryConnection(sessionId);
    }

    @Override
    public Map<Long, ChannelHandlerContext> connectionSnapshotInOwnerThread() {
        return table.queryConnections();
    }
}
