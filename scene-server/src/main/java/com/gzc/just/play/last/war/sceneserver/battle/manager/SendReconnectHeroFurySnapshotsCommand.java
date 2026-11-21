package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** SendReconnectHeroFurySnapshotsCommand：owner 线程内重入本方法。 */
public class SendReconnectHeroFurySnapshotsCommand implements BattleCommand {

    /** 重入参数 playerGuid。 */
    private final long playerGuid;

    public SendReconnectHeroFurySnapshotsCommand(long playerGuid) {
        this.playerGuid = playerGuid;
    }

    @Override
    public void execute(BattleSession session) {
        session.sendReconnectHeroFurySnapshots(playerGuid);
    }
}
