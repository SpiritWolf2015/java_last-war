package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** SetAutoAttackCommand：owner 线程内重入本方法。 */
public class SetAutoAttackCommand implements BattleCommand {

    /** 重入参数 playerId。 */
    private final long playerId;

    /** 重入参数 targetObjGuid。 */
    private final long targetObjGuid;

    /** 重入参数 nowMillis。 */
    private final long nowMillis;

    public SetAutoAttackCommand(long playerId, long targetObjGuid, long nowMillis) {
        this.playerId = playerId;
        this.targetObjGuid = targetObjGuid;
        this.nowMillis = nowMillis;
    }

    @Override
    public void execute(BattleSession session) {
        session.setAutoAttack(playerId, targetObjGuid, nowMillis);
    }
}
