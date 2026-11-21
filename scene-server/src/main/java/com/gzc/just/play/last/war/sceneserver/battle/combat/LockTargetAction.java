package com.gzc.just.play.last.war.sceneserver.battle.combat;

import java.util.function.Consumer;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/** 锁定目标动作：委托宿主在 battle 线程内完成目标锁定与自动普攻切换。 */
public class LockTargetAction implements Consumer<BattleSession> {

    /** 承载锁定逻辑的应用服务。 */
    private final BattleCombatAppService owner;

    /** 用户 ID。 */
    private final long userId;

    /** 目标对象 GUID。 */
    private final long tid;

    public LockTargetAction(BattleCombatAppService owner, long userId, long tid) {
        this.owner = owner;
        this.userId = userId;
        this.tid = tid;
    }

    @Override
    public void accept(BattleSession session) {
        owner.runLockTarget(session, userId, tid);
    }
}
