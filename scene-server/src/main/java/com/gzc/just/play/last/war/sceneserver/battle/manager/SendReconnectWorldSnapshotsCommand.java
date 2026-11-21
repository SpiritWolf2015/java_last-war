package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** SendReconnectWorldSnapshotsCommand：owner 线程内重入本方法。 */
public class SendReconnectWorldSnapshotsCommand implements BattleCommand {

    /** 重入参数 playerGuid。 */
    private final long playerGuid;

    public SendReconnectWorldSnapshotsCommand(long playerGuid) {
        this.playerGuid = playerGuid;
    }

    @Override
    public void execute(BattleSession session) {
        session.sendReconnectWorldSnapshots(playerGuid);
    }
}
