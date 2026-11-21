package com.gzc.just.play.last.war.centralserver.guild;

import java.util.function.Supplier;

/** 加入公会异步任务的具名 Supplier，替代 supplyAsync 的 lambda（JVM 热更 H2）。 */
public class JoinGuildSupplier implements Supplier<Boolean> {

    private final GuildManager host;

    private final Long playerId;

    private final Long guildId;

    /** 构造任务。 */
    public JoinGuildSupplier(GuildManager host, Long playerId, Long guildId) {
        this.host = host;
        this.playerId = playerId;
        this.guildId = guildId;
    }

    @Override
    public Boolean get() {
        return host.computeJoinGuild(playerId, guildId);
    }
}
