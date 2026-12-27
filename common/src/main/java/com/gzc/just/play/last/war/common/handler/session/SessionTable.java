package com.gzc.just.play.last.war.common.handler.session;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.annotation.MessagePeer;
import com.gzc.just.play.last.war.common.handler.FrameworkServerType;
import com.gzc.just.play.last.war.common.handler.InboundHandlerLookup;
import com.gzc.just.play.last.war.common.handler.ServerSession;
import com.gzc.just.play.last.war.common.layer.tcpsession.TcpSessionDao;
import com.gzc.just.play.last.war.common.scanner.MessageDeserializerScanner;

/**
 * TCP 会话状态仓储：唯一持有会话表、连接表、会话记录与 ID 序列，
 * 只暴露按主键定位的类 DB 语句式增删改查入口，SHALL NOT 把 pojo 交给上层。
 */
public class SessionTable implements TcpSessionDao {

    private static final Logger LOGGER = LoggerFactory.getLogger(SessionTable.class);

    private final FrameworkServerType serverType;

    private final InboundHandlerLookup handlerManager;

    private final MessagePeer fixedInboundPeer;

    private final Map<Long, ServerSession> sessions = new HashMap<>();

    private final Map<Long, ChannelHandlerContext> connections = new HashMap<>();

    private final Map<Long, SessionRecord> records = new HashMap<>();

    private long sessionIdGenerator = 1000;

    /**
     * @param serverType 服务器类型
     * @param handlerManager 入站处理器只读注册表
     * @param fixedInboundPeer 监听端口固定的入站发送方
     */
    public SessionTable(FrameworkServerType serverType, InboundHandlerLookup handlerManager,
        MessagePeer fixedInboundPeer) {
        this.serverType = serverType;
        this.handlerManager = handlerManager;
        this.fixedInboundPeer = fixedInboundPeer;
    }

    /** INSERT 会话与记录，返回生成的主键。 */
    public long insertSession(ChannelHandlerContext ctx, MessageDeserializerScanner scanner) {
        long sessionId = ++sessionIdGenerator;
        deleteSession(sessionId);
        ServerSession session = new ServerSession(sessionId, ctx, serverType, handlerManager,
            fixedInboundPeer, scanner);
        session.start();
        sessions.put(sessionId, session);
        records.put(sessionId, new SessionRecord(sessionId, System.currentTimeMillis()));
        LOGGER.debug("Started virtual thread session: {} for server: {}", sessionId, serverType.getName());
        return sessionId;
    }

    /** INSERT 连接登记。 */
    public void insertConnection(long sessionId, ChannelHandlerContext ctx) {
        connections.put(sessionId, ctx);
    }

    /** UPDATE 连接登记（按会话 ID 定位）。 */
    public void updateConnection(long sessionId, ChannelHandlerContext ctx) {
        connections.put(sessionId, ctx);
    }

    /** UPDATE 会话消息（按会话 ID 定位），返回是否成功入队。 */
    public boolean updateMessage(long sessionId, int messageId, byte[] messageBytes) {
        ServerSession session = sessions.get(sessionId);
        if (session == null) {
            LOGGER.warn("Session {} not found for server: {}, ignoring message: {}",
                sessionId, serverType.getName(), messageId);
            return false;
        }
        boolean submitted = session.submitMessage(messageId, messageBytes);
        if (submitted) {
            SessionRecord record = records.get(sessionId);
            if (record != null) {
                record.setMessageCount(record.getMessageCount() + 1);
            }
        }
        return submitted;
    }

    /** DELETE 会话、连接与记录（按会话 ID 定位）。 */
    public void deleteSession(long sessionId) {
        ServerSession session = sessions.remove(sessionId);
        if (session != null) {
            session.stop();
            LOGGER.debug("Stopped virtual thread session: {} for server: {}", sessionId, serverType.getName());
        }
        records.remove(sessionId);
        connections.remove(sessionId);
    }

    /** DELETE 连接登记（按会话 ID 定位）。 */
    public void deleteConnection(long sessionId) {
        connections.remove(sessionId);
    }

    /** DELETE 全部会话与连接。 */
    public void deleteAll() {
        List<Long> sessionIds = queryAllSessionIds();
        for (Long sessionId : sessionIds) {
            deleteSession(sessionId);
        }
        connections.clear();
    }

    /** SELECT 指定会话是否活跃。 */
    public boolean querySessionActive(long sessionId) {
        return records.containsKey(sessionId);
    }

    /** SELECT 活跃会话数。 */
    public int querySessionCount() {
        return records.size();
    }

    /** SELECT 活跃连接数。 */
    public int queryConnectionCount() {
        return connections.size();
    }

    /** SELECT 指定会话的连接上下文。 */
    public ChannelHandlerContext queryConnection(long sessionId) {
        return connections.get(sessionId);
    }

    /** SELECT 活跃连接表的不可变快照。 */
    public Map<Long, ChannelHandlerContext> queryConnections() {
        return Map.copyOf(connections);
    }

    /** SELECT 全部会话主键。 */
    public List<Long> queryAllSessionIds() {
        return new ArrayList<>(sessions.keySet());
    }

    /** SELECT 指定会话的累计消息数。 */
    public int queryMessageCount(long sessionId) {
        SessionRecord record = records.get(sessionId);
        return record == null ? 0 : record.getMessageCount();
    }
}
