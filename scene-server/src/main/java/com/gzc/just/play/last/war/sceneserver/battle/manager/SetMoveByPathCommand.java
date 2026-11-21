package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** SetMoveByPathCommand：owner 线程内重入本方法。 */
public class SetMoveByPathCommand implements BattleCommand {

    /** 重入参数 playerId。 */
    private final long playerId;

    /** 重入参数 pathIndex。 */
    private final int pathIndex;

    /** 重入参数 nodeIndex。 */
    private final int nodeIndex;

    /** 重入参数 forward。 */
    private final boolean forward;

    /** 重入参数 nowMillis。 */
    private final long nowMillis;

    public SetMoveByPathCommand(long playerId, int pathIndex, int nodeIndex, boolean forward, long nowMillis) {
        this.playerId = playerId;
        this.pathIndex = pathIndex;
        this.nodeIndex = nodeIndex;
        this.forward = forward;
        this.nowMillis = nowMillis;
    }

    @Override
    public void execute(BattleSession session) {
        session.setMoveByPath(playerId, pathIndex, nodeIndex, forward, nowMillis);
    }
}
