package com.gzc.just.play.last.war.sceneserver.battle.world;

/**
 * Hero 级 `MoveByPath(90005)` 持续推进运行态。
 * <p>
 * 对齐 C++ `CSSAI_HeroRobot` 的 `m_bIfMoveByPath / m_un8ChoosedPath / m_un16PathIndex / m_bIfPathForward`。
 */
public class HeroMoveByPathRuntime {

    private final long playerGuid;
    private final int pathIndex;
    private final int nodeIndex;
    private final boolean forward;
    private final long lastMoveIssueTimeMillis;

    public HeroMoveByPathRuntime(long playerGuid,
                                 int pathIndex,
                                 int nodeIndex,
                                 boolean forward,
                                 long lastMoveIssueTimeMillis) {
        this.playerGuid = playerGuid;
        this.pathIndex = pathIndex;
        this.nodeIndex = nodeIndex;
        this.forward = forward;
        this.lastMoveIssueTimeMillis = Math.max(0L, lastMoveIssueTimeMillis);
    }

    public long getPlayerGuid() {
        return playerGuid;
    }

    public int getPathIndex() {
        return pathIndex;
    }

    public int getNodeIndex() {
        return nodeIndex;
    }

    public boolean isForward() {
        return forward;
    }

    public long getLastMoveIssueTimeMillis() {
        return lastMoveIssueTimeMillis;
    }
}
