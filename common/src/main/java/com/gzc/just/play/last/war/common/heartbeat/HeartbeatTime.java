package com.gzc.just.play.last.war.common.heartbeat;

import com.google.protobuf.InvalidProtocolBufferException;
import com.google.protobuf.MessageLite;
import com.google.protobuf.Parser;

/**
 * 心跳报文的时间字段提取。
 *
 * 四个心跳消息（GSToCS.Asking / SSToCS.AskPing / GSToSS.AskPing 及其响应）结构相同：
 * field 1 = msgid，field 2 = time。心跳响应只需要原样带回时间用于计算往返耗时，
 * 因此这里统一按 (byte[] | 目标类型 | 其它同构类型) 三种入站形态取值，取不到时回退 0，
 * 不因为反序列化器登记的是同值异构类型（例如 16385 登记成了 GCToSS.AskPingSS）就不回包。
 */
public final class HeartbeatTime {

    private HeartbeatTime() {
    }

    public static long extract(Object message, MessageLite expectedType) {
        if (message == null) {
            return 0L;
        }
        if (message instanceof byte[] bytes) {
            try {
                @SuppressWarnings("unchecked")
                Parser<?> parser = expectedType.getParserForType();
                MessageLite parsed = (MessageLite) parser.parseFrom(bytes);
                return timeOf(parsed);
            } catch (InvalidProtocolBufferException e) {
                return 0L;
            }
        }
        if (message instanceof MessageLite lite) {
            return timeOf(lite);
        }
        return 0L;
    }

    private static long timeOf(MessageLite msg) {
        // 所有心跳消息都是 field 1 = msgid、field 2 = time；这里只读 time，避免为四个类型各写一个分支。
        try {
            java.lang.reflect.Method has = msg.getClass().getMethod("hasTime");
            if (!(boolean) has.invoke(msg)) {
                return 0L;
            }
            java.lang.reflect.Method get = msg.getClass().getMethod("getTime");
            return (long) get.invoke(msg);
        } catch (ReflectiveOperationException e) {
            return 0L;
        }
    }
}
