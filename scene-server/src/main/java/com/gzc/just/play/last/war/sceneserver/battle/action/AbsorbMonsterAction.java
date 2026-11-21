package com.gzc.just.play.last.war.sceneserver.battle.action;

import java.util.function.Consumer;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/**
 * 吸怪动作的 battle 线程 Consumer，替代 lambda，符合 JVM 热更一文件一主体规范。
 */
public class AbsorbMonsterAction implements Consumer<BattleSession> {

    private final BattleSpecialActionAppUtils owner;

    private final long userId;

    private final int slot;

    /** 构造吸怪动作。 */
    public AbsorbMonsterAction(BattleSpecialActionAppUtils owner, long userId, int slot) {
        this.owner = owner;
        this.userId = userId;
        this.slot = slot;
    }

    @Override
    public void accept(BattleSession session) {
        owner.runAbsorbMonster(session, userId, slot);
    }
}
