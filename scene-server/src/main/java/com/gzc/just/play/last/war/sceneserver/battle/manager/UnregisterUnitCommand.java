package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** UnregisterUnitCommand：owner 线程内重入本方法。 */
public class UnregisterUnitCommand implements BattleCommand {

    /** 重入参数 objGuid。 */
    private final long objGuid;

    /** 重入参数 reason。 */
    private final String reason;

    public UnregisterUnitCommand(long objGuid, String reason) {
        this.objGuid = objGuid;
        this.reason = reason;
    }

    @Override
    public void execute(BattleSession session) {
        session.unregisterUnit(objGuid, reason);
    }
}
