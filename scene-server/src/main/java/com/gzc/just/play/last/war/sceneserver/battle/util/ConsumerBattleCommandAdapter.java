package com.gzc.just.play.last.war.sceneserver.battle.util;

import java.util.function.Consumer;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/**
 * 把 Consumer<BattleSession> 适配为 BattleCommand，替代方法引用。
 */
public class ConsumerBattleCommandAdapter implements BattleCommand {

    private final Consumer<BattleSession> action;

    /**
     * 构造适配器。
     *
     * @param action 待在 battle 线程内执行的动作
     */
    public ConsumerBattleCommandAdapter(Consumer<BattleSession> action) {
        this.action = action;
    }

    @Override
    public void execute(BattleSession session) {
        action.accept(session);
    }
}
