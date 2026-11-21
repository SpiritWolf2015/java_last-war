package com.gzc.just.play.last.war.sceneserver.battle.combat;

import java.util.function.Consumer;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/** 战斗内普攻动作：委托宿主执行。 */
public class AttackInBattleAction implements Consumer<BattleSession> {

    /** 承载攻击逻辑的应用服务。 */
    private final BattleCombatAppService owner;

    /** 用户 ID。 */
    private final long userId;

    /** 技能 ID。 */
    private final int skillId;

    public AttackInBattleAction(BattleCombatAppService owner, long userId, int skillId) {
        this.owner = owner;
        this.userId = userId;
        this.skillId = skillId;
    }

    @Override
    public void accept(BattleSession session) {
        owner.handleAttackInBattle(session, userId, skillId);
    }
}
