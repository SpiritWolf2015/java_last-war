package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** DisableGuideBornSoldierByCloseStepCommand：owner 线程内重入本方法。 */
public class DisableGuideBornSoldierByCloseStepCommand implements BattleCommand {

    /** 重入参数 closeStepId。 */
    private final int closeStepId;

    public DisableGuideBornSoldierByCloseStepCommand(int closeStepId) {
        this.closeStepId = closeStepId;
    }

    @Override
    public void execute(BattleSession session) {
        session.disableGuideBornSoldierByCloseStep(closeStepId);
    }
}
