package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** UpdateAltarHeldNpcIconCommand：owner 线程内重入本方法。 */
public class UpdateAltarHeldNpcIconCommand implements BattleCommand {

    /** 重入参数 altarGuid。 */
    private final long altarGuid;

    /** 重入参数 objType。 */
    private final int objType;

    /** 重入参数 ownerGuid。 */
    private final long ownerGuid;

    /** 重入参数 enabled。 */
    private final boolean enabled;

    public UpdateAltarHeldNpcIconCommand(long altarGuid, int objType, long ownerGuid, boolean enabled) {
        this.altarGuid = altarGuid;
        this.objType = objType;
        this.ownerGuid = ownerGuid;
        this.enabled = enabled;
    }

    @Override
    public void execute(BattleSession session) {
        session.updateAltarHeldNpcIcon(altarGuid, objType, ownerGuid, enabled);
    }
}
