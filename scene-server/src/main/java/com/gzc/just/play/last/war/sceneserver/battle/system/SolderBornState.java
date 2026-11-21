package com.gzc.just.play.last.war.sceneserver.battle.system;

/** 兵线出兵游标（对齐 C++ `SMapCurtBornSolderInfo`）。 */
public class SolderBornState {
    final int pathId;

    /** 本轮已出第几只（对齐 C++ `curtBornSolderPos`）。 */
    int curtBornSolderPos;

    /** 已出满几轮（对齐 C++ `curtBornSolderTimes`）。 */
    int curtBornSolderTimes;

    SolderBornState(int pathId) {
        this.pathId = pathId;
        this.curtBornSolderPos = 0;
        this.curtBornSolderTimes = 0;
    }
}
