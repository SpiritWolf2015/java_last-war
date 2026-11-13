package com.gzc.just.play.last.war.common.actor;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

/**
 * 全局命令输入箱：有界队列，外部线程投递、全局 actor 线程消费。
 *
 * <p>这是进程级唯一保留的并发结构（跨线程投递通道）；队列满时 SHALL 显式失败，
 * SHALL NOT 静默丢弃命令。
 */
public class ProcessGlobalInbox implements ProcessDao {

    /** 默认队列容量。 */
    public static final int DEFAULT_CAPACITY = 4096;

    private final BlockingQueue<ProcessGlobalCommand> commands;

    /** 以默认容量构造输入箱。 */
    public ProcessGlobalInbox() {
        this(DEFAULT_CAPACITY);
    }

    /**
     * 以指定容量构造输入箱。
     *
     * @param capacity 队列容量，必须大于 0
     */
    public ProcessGlobalInbox(int capacity) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be > 0");
        }
        this.commands = new ArrayBlockingQueue<>(capacity);
    }

    /**
     * 投递一条命令，队列满时返回 false。
     *
     * @param command 待投递命令
     * @return 成功入队返回 true；命令为空或队列已满返回 false
     */
    public boolean offer(ProcessGlobalCommand command) {
        if (command == null) {
            return false;
        }
        return commands.offer(command);
    }

    /**
     * 阻塞等待一条命令。
     *
     * @param timeout 等待时长
     * @param unit 时间单位
     * @return 取到的命令，超时返回 null
     * @throws InterruptedException 等待被中断
     */
    public ProcessGlobalCommand poll(long timeout, TimeUnit unit) throws InterruptedException {
        return commands.poll(timeout, unit);
    }

    /**
     * 立即取出一条命令。
     *
     * @return 取到的命令，队列为空返回 null
     */
    public ProcessGlobalCommand poll() {
        return commands.poll();
    }

    /**
     * 查询当前待执行命令数。
     *
     * @return 待执行命令数
     */
    public int size() {
        return commands.size();
    }
}
