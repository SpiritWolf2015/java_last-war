package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** SetPlayerObserverCommand：owner 线程内重入本方法。 */
public class SetPlayerObserverCommand implements BattleCommand {

    /** 重入参数 playerGuid。 */
    private final long playerGuid;

    /** 重入参数 isObserver。 */
    private final boolean isObserver;

    public SetPlayerObserverCommand(long playerGuid, boolean isObserver) {
        this.playerGuid = playerGuid;
        this.isObserver = isObserver;
    }

    @Override
    public void execute(BattleSession session) {
        session.setPlayerObserver(playerGuid, isObserver);
    }
}
