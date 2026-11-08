package com.gzc.just.play.last.war.sceneserver.move.astar;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * C++ SSMoveMgr 的三角静态阻挡方向（ETriDir）。
 * <p>
 * 注意：C++ 的三角阻挡主要用于“移动/碰撞阶段”的精细判定；
 * Java 侧当前阶段会将其用于网格可走性近似（避免寻路生成必撞路径）。
 */
public enum TriBlockDir implements InBattlePojo {
    NONE, LEFT_UP, RIGHT_UP, RIGHT_BELOW, LEFT_BELOW
}
