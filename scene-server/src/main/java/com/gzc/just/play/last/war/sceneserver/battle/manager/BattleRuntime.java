package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;

/** BattleRuntime（自 BattleSessionRuntimeFactory 拆分出的顶层类型）。 */
public final class BattleRuntime {
    final BattleInfo battleInfo;

    final BattleSession battleSession;

    public BattleRuntime(BattleInfo battleInfo, BattleSession battleSession) {
        this.battleInfo = battleInfo;
        this.battleSession = battleSession;
    }

    public BattleInfo getBattleInfo() {
        return battleInfo;
    }

    public BattleSession getBattleSession() {
        return battleSession;
    }
}
