package com.gzc.just.play.last.war.centralserver.guild;

import java.util.function.Supplier;

import com.gzc.just.play.last.war.centralserver.guild.model.Guild;

/** 创建公会异步任务的具名 Supplier，替代 supplyAsync 的 lambda（JVM 热更 H2）。 */
public class CreateGuildSupplier implements Supplier<Guild> {

    private final GuildManager host;

    private final Long playerId;

    private final String guildName;

    private final String guildDesc;

    /** 构造任务。 */
    public CreateGuildSupplier(GuildManager host, Long playerId, String guildName, String guildDesc) {
        this.host = host;
        this.playerId = playerId;
        this.guildName = guildName;
        this.guildDesc = guildDesc;
    }

    @Override
    public Guild get() {
        return host.computeCreateGuild(playerId, guildName, guildDesc);
    }
}
