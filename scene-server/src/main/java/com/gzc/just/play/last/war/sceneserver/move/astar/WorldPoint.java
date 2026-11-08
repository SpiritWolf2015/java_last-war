package com.gzc.just.play.last.war.sceneserver.move.astar;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 世界坐标下的 2D 点（x,z）。
 */
public record WorldPoint(double x, double z) implements InBattlePojo {
}
