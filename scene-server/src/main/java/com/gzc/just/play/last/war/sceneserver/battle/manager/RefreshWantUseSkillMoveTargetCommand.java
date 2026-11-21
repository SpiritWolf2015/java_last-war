package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** RefreshWantUseSkillMoveTargetCommand：owner 线程内重入本方法。 */
public class RefreshWantUseSkillMoveTargetCommand implements BattleCommand {

    /** 重入参数 playerId。 */
    private final long playerId;

    /** 重入参数 targetX。 */
    private final double targetX;

    /** 重入参数 targetZ。 */
    private final double targetZ;

    /** 重入参数 nowMillis。 */
    private final long nowMillis;

    public RefreshWantUseSkillMoveTargetCommand(long playerId, double targetX, double targetZ, long nowMillis) {
        this.playerId = playerId;
        this.targetX = targetX;
        this.targetZ = targetZ;
        this.nowMillis = nowMillis;
    }

    @Override
    public void execute(BattleSession session) {
        session.refreshWantUseSkillMoveTarget(playerId, targetX, targetZ, nowMillis);
    }
}
