package com.gzc.just.play.last.war.centralserver.guild;

import java.util.function.Supplier;

import com.gzc.just.play.last.war.centralserver.guild.model.Guild;

/** 查询玩家公会异步任务的具名 Supplier，替代 supplyAsync 的 lambda（JVM 热更 H2）。 */
public class GetPlayerGuildSupplier implements Supplier<Guild> {

    private final GuildManager host;

    private final Long playerId;

    /** 构造任务。 */
    public GetPlayerGuildSupplier(GuildManager host, Long playerId) {
        this.host = host;
        this.playerId = playerId;
    }

    @Override
    public Guild get() {
        return host.computeGetPlayerGuild(playerId);
    }
}
