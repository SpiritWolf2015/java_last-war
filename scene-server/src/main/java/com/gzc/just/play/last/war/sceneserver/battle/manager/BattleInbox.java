package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Battle 输入箱：承接外部线程投递的消息与命令。
 * <p>
 * 约束：真正执行发生在 battle 虚拟线程的 tick 中。
 */
public class BattleInbox {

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
