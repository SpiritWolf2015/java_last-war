package com.gzc.just.play.last.war.sceneserver.sight.cssight;

/**
 * 对齐 C++ ESightType 的最小枚举。
 * - DEFAULT：普通视野（通常按 light/距离判定）
 * - CAMP：按阵营聚合的视野（后续扩展）
 * - OB：观察者/上帝视角，全图可见（后续扩展）
 * - SPECIAL：专用分组视野（非 CAMP/OB，用于关卡脚本/阶段隔离等最小闭环）
 */
public enum SightType {
    DEFAULT,
    CAMP,
    OB,
    SPECIAL
}

