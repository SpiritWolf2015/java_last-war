package com.gzc.just.play.last.war.sceneserver.battle.manager;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleHurtRuleService;

/** BattleRuntime（自 BattleSessionRuntimeFactory 拆分出的顶层类型）。 */
public final class BattleRuntime {
    final BattleInfo battleInfo;

    final BattleSession battleSession;
    final BattleHurtRuleService hurtRuleService;

    public BattleRuntime(BattleInfo battleInfo, BattleSession battleSession) {
        this(battleInfo, battleSession, null);
    }

    public BattleRuntime(BattleInfo battleInfo, BattleSession battleSession,
        BattleHurtRuleService hurtRuleService) {
        this.battleInfo = battleInfo;
        this.battleSession = battleSession;
        this.hurtRuleService = hurtRuleService;
    }

    public BattleInfo getBattleInfo() {
        return battleInfo;
    }

    public BattleHurtRuleService getHurtRuleService() {
        return hurtRuleService;
    }    public BattleSession getBattleSession() {
        return battleSession;
    }
}
