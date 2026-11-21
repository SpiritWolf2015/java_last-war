package com.gzc.just.play.last.war.centralserver.message.handler;

import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 加入公会结果回调，替代 thenAccept 的 lambda（JVM 热更 H2）。 */
public class JoinGuildResultConsumer implements Consumer<Boolean> {

    private static final Logger LOGGER = LoggerFactory.getLogger(JoinGuildResultConsumer.class);

    private final Long playerId;

    private final Long guildId;

    /** 构造回调。 */
    public JoinGuildResultConsumer(Long playerId, Long guildId) {
        this.playerId = playerId;
        this.guildId = guildId;
    }

    @Override
    public void accept(Boolean success) {
        if (success) {
            LOGGER.info("Player {} joined guild: {}", playerId, guildId);
        } else {
            LOGGER.warn("Failed to join guild {} for player: {}", guildId, playerId);
        }
    }
}
