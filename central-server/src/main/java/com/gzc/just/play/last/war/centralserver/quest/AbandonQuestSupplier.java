package com.gzc.just.play.last.war.centralserver.quest;

import java.util.function.Supplier;

/** 放弃任务异步任务的具名 Supplier，替代 supplyAsync 的 lambda（JVM 热更 H2）。 */
public class AbandonQuestSupplier implements Supplier<Boolean> {

    private final QuestManager host;

    private final Long playerId;

    private final Long questId;

    /** 构造任务。 */
    public AbandonQuestSupplier(QuestManager host, Long playerId, Long questId) {
        this.host = host;
        this.playerId = playerId;
        this.questId = questId;
    }

    @Override
    public Boolean get() {
        return host.computeAbandonQuest(playerId, questId);
    }
}
