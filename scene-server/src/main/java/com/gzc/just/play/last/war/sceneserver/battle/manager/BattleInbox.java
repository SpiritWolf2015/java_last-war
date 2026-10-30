package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.concurrent.ConcurrentLinkedQueue;

import io.netty.channel.ChannelHandlerContext;

/**
 * Battle 输入箱：承接外部线程投递的消息与命令。
 * <p>
 * 约束：真正执行发生在 battle 虚拟线程的 tick 中。
 */
public class BattleInbox {

    public static class NetMessage {
        private final long playerId;

        private final int messageId;

        private final byte[] messageBytes;

        private final long timestamp;

        private final ChannelHandlerContext ctx;

        public NetMessage(long playerId, int messageId, byte[] messageBytes, ChannelHandlerContext ctx) {
            this.playerId = playerId;
            this.messageId = messageId;
            this.messageBytes = messageBytes;
            this.timestamp = System.currentTimeMillis();
            this.ctx = ctx;
        }

        public long getPlayerId() {
            return playerId;
        }

        public int getMessageId() {
            return messageId;
        }

        public byte[] getMessageBytes() {
            return messageBytes;
        }

        public long getTimestamp() {
            return timestamp;
        }

        public ChannelHandlerContext getCtx() {
            return ctx;
        }
    }

    private final ConcurrentLinkedQueue<NetMessage> messages = new ConcurrentLinkedQueue<>();

    private final ConcurrentLinkedQueue<BattleCommand> commands = new ConcurrentLinkedQueue<>();

    public boolean offerMessage(NetMessage msg) {
        if (msg == null) {
            return false;
        }
        return messages.offer(msg);
    }

    public boolean offerCommand(BattleCommand cmd) {
        if (cmd == null) {
            return false;
        }
        return commands.offer(cmd);
    }

    public NetMessage pollMessage() {
        return messages.poll();
    }

    public BattleCommand pollCommand() {
        return commands.poll();
    }

    public int getMessageQueueSize() {
        return messages.size();
    }

    public int getCommandQueueSize() {
        return commands.size();
    }

    public boolean isEmpty() {
        return messages.isEmpty() && commands.isEmpty();
    }
}
