package com.gzc.just.play.last.war.centralserver.guild;

import java.util.function.Supplier;

/** 离开公会异步任务的具名 Supplier，替代 supplyAsync 的 lambda（JVM 热更 H2）。 */
public class LeaveGuildSupplier implements Supplier<Boolean> {

    private final GuildManager host;

    private final Long playerId;

    /** 构造任务。 */
    public LeaveGuildSupplier(GuildManager host, Long playerId) {
        this.host = host;
        this.playerId = playerId;
    }

    @Override
    public Boolean get() {
        return host.computeLeaveGuild(playerId);
    }
}
