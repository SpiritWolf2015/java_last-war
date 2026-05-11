package com.gzc.just.play.last.war.sceneserver.sight.cssight;

/**
 * 描述视野分组，对应 C++ 多个 CSSight 实例的设计。
 *
 * <p>C++ 中通过多个 CSSight 实例来实现不同分组（阵营、专用、OB 等）的视野隔离，
 * Java 侧用 SightGroup 枚举来表达这种分组语义，与 SightType（视野判定机制）正交。
 *
 * <ul>
 *   <li>{@link #DEFAULT}：默认分组（如全图普通视野）</li>
 *   <li>{@link #CAMP}：阵营分组（同阵营共享视野）</li>
 *   <li>{@link #SPECIAL}：专用分组（关卡脚本/阶段隔离等最小闭环）</li>
 *   <li>{@link #OB}：观察者/上帝视角分组（全图可见）</li>
 * </ul>
 */
public enum SightGroup {
    DEFAULT,
    CAMP,
    SPECIAL,
    OB
}
