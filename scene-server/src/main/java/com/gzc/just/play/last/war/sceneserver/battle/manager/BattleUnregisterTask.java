package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;
import com.gzc.just.play.last.war.sceneserver.process.BattleUnregisterSink;

/** 战斗注册表清理命令：由进程全局 actor 线程执行注销。 */
public class BattleUnregisterTask implements ProcessGlobalCommand {

    /** 战斗会话注册表。 */
    private final BattleUnregisterSink sessionRegistry;

    /** 战斗 ID。 */
    private final Long battleId;

    public BattleUnregisterTask(BattleUnregisterSink sessionRegistry, Long battleId) {
        this.sessionRegistry = sessionRegistry;
        this.battleId = battleId;
    }

    @Override
    public void execute() {
        sessionRegistry.unregisterBattle(battleId);
    }
}
