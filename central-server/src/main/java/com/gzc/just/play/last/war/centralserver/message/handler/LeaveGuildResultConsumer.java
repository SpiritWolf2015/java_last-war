package com.gzc.just.play.last.war.centralserver.message.handler;

import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 离开公会结果回调，替代 thenAccept 的 lambda（JVM 热更 H2）。 */
public class LeaveGuildResultConsumer implements Consumer<Boolean> {

    private static final Logger LOGGER = LoggerFactory.getLogger(LeaveGuildResultConsumer.class);

    private final Long playerId;

    /** 构造回调。 */
    public LeaveGuildResultConsumer(Long playerId) {
        this.playerId = playerId;
    }

    @Override
    public void accept(Boolean success) {
        if (success) {
            LOGGER.info("Player {} left guild", playerId);
        } else {
            LOGGER.warn("Failed to leave guild for player: {}", playerId);
        }
    }
}
