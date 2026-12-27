package com.gzc.just.play.last.war.common.handler.session;

import lombok.Getter;
import lombok.Setter;

import com.gzc.just.play.last.war.common.layer.tcpsession.TcpSessionPojo;

/** 会话状态记录，按会话 ID 定位；只由 SessionTable 创建、持有与更新。 */
@Getter
@Setter
public class SessionRecord implements TcpSessionPojo {

    private final long sessionId;

    private final long createdAt;

    private int messageCount;

    /**
     * @param sessionId 会话 ID（主键）
     * @param createdAt 创建时间戳（毫秒）
     */
    public SessionRecord(long sessionId, long createdAt) {
        this.sessionId = sessionId;
        this.createdAt = createdAt;
        this.messageCount = 0;
    }
}
