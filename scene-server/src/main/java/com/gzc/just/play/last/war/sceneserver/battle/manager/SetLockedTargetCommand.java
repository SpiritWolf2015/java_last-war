package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** SetLockedTargetCommand：owner 线程内重入本方法。 */
public class SetLockedTargetCommand implements BattleCommand {

    /** 重入参数 playerGuid。 */
    private final long playerGuid;

    /** 重入参数 targetObjGuid。 */
    private final long targetObjGuid;

    public SetLockedTargetCommand(long playerGuid, long targetObjGuid) {
        this.playerGuid = playerGuid;
        this.targetObjGuid = targetObjGuid;
    }

    @Override
    public void execute(BattleSession session) {
        session.setLockedTarget(playerGuid, targetObjGuid);
    }
}
