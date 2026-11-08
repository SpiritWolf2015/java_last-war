package com.gzc.just.play.last.war.sceneserver.sight.cssight;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 对齐 C++ ESightType 的最小枚举（视野判定机制）。
 *
 * <p>C++ 中 {@code enum ESightType { ESightType_Normal, ESightType_OB }} 只描述
 * 视野的判定机制，不描述分组。分组通过多个 CSSight 实例实现。
 *
 * <p>Java 侧用 {@link SightType} 描述机制，用 {@link SightGroup} 描述分组，
 * 两个维度正交。
 *
 * <ul>
 *   <li>{@link #DEFAULT}：普通视野（按 light/距离判定，对应 ESightType_Normal）</li>
 *   <li>{@link #OB}：观察者/上帝视角，全图可见（对应 ESightType_OB）</li>
 * </ul>
 */
public enum SightType implements InBattlePojo {
    DEFAULT, OB
}
