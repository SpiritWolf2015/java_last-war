package com.gzc.just.play.last.war.centralserver.message.handler;

import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.guild.model.Guild;

/** 创建公会结果回调，替代 thenAccept 的 lambda（JVM 热更 H2）。 */
public class CreateGuildResultConsumer implements Consumer<Guild> {

    private static final Logger LOGGER = LoggerFactory.getLogger(CreateGuildResultConsumer.class);

    private final Long playerId;

    private final String guildName;

    /** 构造回调。 */
    public CreateGuildResultConsumer(Long playerId, String guildName) {
        this.playerId = playerId;
        this.guildName = guildName;
    }

    @Override
    public void accept(Guild guild) {
        if (guild != null) {
            LOGGER.info("Player {} created guild: {}", playerId, guildName);
        } else {
            LOGGER.warn("Failed to create guild {} for player: {}", guildName, playerId);
        }
    }
}
