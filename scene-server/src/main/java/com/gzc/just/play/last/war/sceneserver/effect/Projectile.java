package com.gzc.just.play.last.war.sceneserver.effect;

import java.util.HashSet;
import java.util.Set;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/** Projectile（自 FlyEffect 拆分出的顶层类型）。 */
public final class Projectile {
    int projectileId;

    double x;

    double z;

    double dirX;

    double dirZ;

    long launchTimeMillis;

    /** Area：下一次触发 AoE 的时刻（对齐 C++ tLastEffectTime 的用法）。 */
    long nextAreaEffectTimeMillis;

    boolean ended;

    boolean destroyNotified;

    // Follow/Bounce/AutoFind
    GameUnit target;

    // Boomerang
    boolean turningBack;

    /**
     * Bounce 命中历史数量（对齐 C++ `lHitTargetsArr.GetCurSize()` 的计数语义）。
     * <p>
     * 说明：即使允许重复命中，C++ 也会把命中目标追加到 `lHitTargetsArr`，
     * 并用其 size 做"弹跳次数"判断。
     */
    int hitHistoryCount;

    /** 已命中目标集合：仅用于 BOUNCE_NO_REPEAT（以及 Direct/Boomerang 的"同目标不重复命中"）。 */
    final Set<Long> hitTargets = new HashSet<>();
}
