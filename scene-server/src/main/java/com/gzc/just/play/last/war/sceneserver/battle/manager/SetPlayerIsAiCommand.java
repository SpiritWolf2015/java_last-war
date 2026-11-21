package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** SetPlayerIsAiCommand：owner 线程内重入本方法。 */
public class SetPlayerIsAiCommand implements BattleCommand {

    /** 重入参数 playerGuid。 */
    private final long playerGuid;

    /** 重入参数 isAi。 */
    private final boolean isAi;

    public SetPlayerIsAiCommand(long playerGuid, boolean isAi) {
        this.playerGuid = playerGuid;
        this.isAi = isAi;
    }

    @Override
    public void execute(BattleSession session) {
        session.setPlayerIsAi(playerGuid, isAi);
    }
}
