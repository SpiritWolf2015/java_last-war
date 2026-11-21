package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.Set;

/** 延迟消息数据结构：实现 Comparable，按到期时间排序（早到期的排在前面）。 */
public class DelayedSendMsg implements Comparable<DelayedSendMsg> {
    final byte[] msgBytes;          // 序列化后的消息

    final int msgId;                // 消息 ID

    final long delayTimeMs;         // 延迟时间（毫秒）

    final long submitTimeMs;        // 提交时间（System.currentTimeMillis()）

    final Set<Long> targetPlayerGuids; // 目标玩家 GUID 集合

    DelayedSendMsg(byte[] msgBytes, int msgId, long delayTimeMs, Set<Long> targetPlayerGuids) {
        this.msgBytes = msgBytes;
        this.msgId = msgId;
        this.delayTimeMs = delayTimeMs;
        this.submitTimeMs = System.currentTimeMillis();
        this.targetPlayerGuids = targetPlayerGuids;
    }

    /** 按到期时间排序（早到期的排在前面）。 */
    @Override
    public int compareTo(DelayedSendMsg other) {
        long myReadyTime = this.submitTimeMs + this.delayTimeMs;
        long otherReadyTime = other.submitTimeMs + other.delayTimeMs;
        return Long.compare(myReadyTime, otherReadyTime);
    }

    /** 判断消息是否已到期。 */
    boolean isReady(long currentTimeMs) {
        return currentTimeMs >= submitTimeMs + delayTimeMs;
    }
}
