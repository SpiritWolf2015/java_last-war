package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** EnableGuideBornSoldierByStepCommand：owner 线程内重入本方法。 */
public class EnableGuideBornSoldierByStepCommand implements BattleCommand {

    /** 重入参数 mapId。 */
    private final int mapId;

    /** 重入参数 stepId。 */
    private final int stepId;

    public EnableGuideBornSoldierByStepCommand(int mapId, int stepId) {
        this.mapId = mapId;
        this.stepId = stepId;
    }

    @Override
    public void execute(BattleSession session) {
        session.enableGuideBornSoldierByStep(mapId, stepId);
    }
}
