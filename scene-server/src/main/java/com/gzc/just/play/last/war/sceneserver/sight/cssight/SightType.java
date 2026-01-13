package com.gzc.just.play.last.war.sceneserver.sight.cssight;

/**
 * 对齐 C++ ESightType 的最小枚举。
 * - DEFAULT：普通视野（通常按 light/距离判定）
 * - CAMP：按阵营聚合的视野（后续扩展）
 * - OB：观察者/上帝视角，全图可见（后续扩展）
 */
public enum SightType {
    DEFAULT,
    CAMP,
    OB
}
