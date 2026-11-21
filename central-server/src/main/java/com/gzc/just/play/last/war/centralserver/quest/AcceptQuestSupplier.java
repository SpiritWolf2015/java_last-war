package com.gzc.just.play.last.war.centralserver.quest;

import java.util.function.Supplier;

/** 接受任务异步任务的具名 Supplier，替代 supplyAsync 的 lambda（JVM 热更 H2）。 */
public class AcceptQuestSupplier implements Supplier<Boolean> {

    private final QuestManager host;

    private final Long playerId;

    private final Long questId;

    /** 构造任务。 */
    public AcceptQuestSupplier(QuestManager host, Long playerId, Long questId) {
        this.host = host;
        this.playerId = playerId;
        this.questId = questId;
    }

    @Override
    public Boolean get() {
        return host.computeAcceptQuest(playerId, questId);
    }
}
