package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** BindPlayerHeroObjGuidCommand：owner 线程内重入本方法。 */
public class BindPlayerHeroObjGuidCommand implements BattleCommand {

    /** 重入参数 playerId。 */
    private final long playerId;

    /** 重入参数 heroObjGuid。 */
    private final long heroObjGuid;

    public BindPlayerHeroObjGuidCommand(long playerId, long heroObjGuid) {
        this.playerId = playerId;
        this.heroObjGuid = heroObjGuid;
    }

    @Override
    public void execute(BattleSession session) {
        session.bindPlayerHeroObjGuid(playerId, heroObjGuid);
    }
}
