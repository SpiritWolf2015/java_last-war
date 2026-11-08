package com.gzc.just.play.last.war.sceneserver.battle.heartbeat;

import java.util.Date;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.gzc.just.play.last.war.common.thread.VirtualExecutors;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;

/**
 * 战斗心跳管理器
 * 定期处理战斗相关的心跳事件
 * 对应C++的OnBattleHeartBeat
 */
@Component
public class BattleHeartbeatManager implements InBattleService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleHeartbeatManager.class);

    @Autowired
    private BattleService battleService;

    /** 心跳时间间隔（毫秒） */
    private static final long HEARTBEAT_INTERVAL = 1000; // 1秒

    /** 最后一次心跳时间 */
    private long lastHeartbeatTime = System.currentTimeMillis();

    /** 心跳计数 */
    private long heartbeatCount = 0;

    private ScheduledExecutorService scheduler;

    private ScheduledFuture<?> heartbeatTask;

    @PostConstruct
    public void init() {
        scheduler = VirtualExecutors.newVirtualScheduledExecutor("scene-battle-heartbeat");
        heartbeatTask =
            scheduler.scheduleAtFixedRate(this::processHeartbeat, 0, HEARTBEAT_INTERVAL, TimeUnit.MILLISECONDS);
    }

    @PreDestroy
    public void destroy() {
        if (heartbeatTask != null) {
            heartbeatTask.cancel(false);
            heartbeatTask = null;
        }
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }
    }

    /**
     * 处理战斗心跳
     * 每1秒执行一次
     */
    public void processHeartbeat() {

        long currentTime = System.currentTimeMillis();
        long tickSpan = currentTime - lastHeartbeatTime;
        lastHeartbeatTime = currentTime;

        heartbeatCount++;

        try {
            // 处理战斗心跳
            battleService.processBattleHeartbeat();

            // 每10秒输出一次日志
            if (heartbeatCount % 10 == 0) {
                logHeartbeatStatus();
            }
        } catch (Exception e) {
            LOGGER.error("Error processing battle heartbeat", e);
        }
    }

    /**
     * 输出心跳状态日志
     */
    private void logHeartbeatStatus() {
        int activeBattleCount = battleService.getActiveBattleCount();

        LOGGER.debug("Battle heartbeat status - heartbeat count: {}, active battle count: {}, time: {}",
            heartbeatCount, activeBattleCount, new Date());
    }

    /**
     * 获取最后一次心跳时间
     */
    public long getLastHeartbeatTime() {
        return lastHeartbeatTime;
    }

    /**
     * 获取心跳计数
     */
    public long getHeartbeatCount() {
        return heartbeatCount;
    }

    /**
     * 重置心跳计数
     */
    public void resetHeartbeatCount() {
        heartbeatCount = 0;
    }
}
