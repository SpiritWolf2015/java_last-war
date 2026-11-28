package com.gzc.just.play.last.war.centralserver.service.persistence;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.repository.StatusRepository;
import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.common.thread.VirtualExecutors;

/**
 * 异步持久化管理器
 * 使用虚拟线程和JUC队列实现写后异步入库
 */
public class AsyncPersistenceManager implements ProcessService {

    private static final Logger LOGGER = LoggerFactory.getLogger(AsyncPersistenceManager.class);

    private final StatusRepository statusRepository;

    private final BlockingQueue<User> userUpdateQueue = new LinkedBlockingQueue<>(10000);

    private final ExecutorService executorService =
        VirtualExecutors.newVirtualPerTaskExecutor("central-async-persistence");

    /** 消费循环标志：关闭回调置 false、10 个消费线程读循环条件，保留 volatile。 */
    private volatile boolean running = true;

    public AsyncPersistenceManager(StatusRepository statusRepository) {
        this.statusRepository = statusRepository;
    }

    /** 由启动壳显式调用。 */
    public void start() {
        // 启动 10 个消费线程
        for (int i = 0; i < 10; i++) {
            executorService.submit(new ProcessQueueRunnable(this));
        }
        LOGGER.info("AsyncPersistenceManager started with 10 virtual thread consumers.");
    }

    /** 由启动壳关闭时显式调用。 */
    public void stop() {
        running = false;
        executorService.shutdown();
        try {
            if (!executorService.awaitTermination(5, TimeUnit.SECONDS)) {
                executorService.shutdownNow();
            }
        } catch (InterruptedException e) {
            executorService.shutdownNow();
        }
    }

    /**
     * 提交用户更新任务
     */
    public void submit(User user) {
        if (!userUpdateQueue.offer(user)) {
            LOGGER.warn("User update queue full! Dropping update for user {}", user.getUserId());
            // 生产环境中这里可能需要降级为同步写或阻塞等待，
            // 当前先记录日志并丢弃或抛出异常。
            // 或者做背压处理。
        }
    }

    void processQueue() {
        while (running && !Thread.currentThread().isInterrupted()) {
            try {
                User user = userUpdateQueue.poll(1, TimeUnit.SECONDS);
                if (user != null) {
                    saveUser(user);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                LOGGER.error("Error processing user update", e);
            }
        }
    }

    private void saveUser(User user) {
        try {
            statusRepository.save(user);
            LOGGER.debug("Async saved user {}", user.getUserId());
        } catch (Exception e) {
            LOGGER.error("Failed to save user {}", user.getUserId(), e);
        }
    }
}
