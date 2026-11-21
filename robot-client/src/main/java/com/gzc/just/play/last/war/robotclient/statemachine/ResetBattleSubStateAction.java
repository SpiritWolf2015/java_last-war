package com.gzc.just.play.last.war.robotclient.statemachine;

import com.github.oxo42.stateless4j.delegates.Action;

/** 进入战斗场景时的重置动作：把 onEntry 的 lambda 改写为具名 Action。 */
public class ResetBattleSubStateAction implements Action {

    private final RobotStateMachine stateMachine;

    /**
     * 构造动作。
     *
     * @param stateMachine 机器人状态机
     */
    public ResetBattleSubStateAction(RobotStateMachine stateMachine) {
        this.stateMachine = stateMachine;
    }

    @Override
    public void doIt() {
        stateMachine.resetBattleSubState();
    }
}
