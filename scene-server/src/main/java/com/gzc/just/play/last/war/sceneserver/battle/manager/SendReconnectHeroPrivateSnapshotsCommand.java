package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** SendReconnectHeroPrivateSnapshotsCommand：owner 线程内重入本方法。 */
public class SendReconnectHeroPrivateSnapshotsCommand implements BattleCommand {

    /** 重入参数 playerGuid。 */
    private final long playerGuid;

    public SendReconnectHeroPrivateSnapshotsCommand(long playerGuid) {
        this.playerGuid = playerGuid;
    }

    @Override
    public void execute(BattleSession session) {
        session.sendReconnectHeroPrivateSnapshots(playerGuid);
    }
}
