package com.gzc.just.play.last.war.common.handler;

import java.util.List;

import com.gzc.just.play.last.war.common.annotation.MessagePeer;

/**
 * 入站消息处理器只读查找窄接口：按 (namespace, msgId) 定位 handler，供会话层持有。
 */
public interface InboundHandlerLookup {

    /** 按候选发送方顺序查找首个命中的 handler。 */
    SimpleMessageHandler findHandler(int messageId, List<MessagePeer> candidates);

    /** 取指定命名空间的消息名称。 */
    String getMessageName(int messageId, MessagePeer namespace);
}
