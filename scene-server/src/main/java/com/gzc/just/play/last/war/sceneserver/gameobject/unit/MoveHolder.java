package com.gzc.just.play.last.war.sceneserver.gameobject.unit;

/**
 * 对齐 C++ MoveEffect 的 MoveHolder：用于在强制位移结束/被打断时回调持有者清理状态。
 * <p>
 * 当前 Java 侧仅做边界语义落点；具体技能效果对象可在后续移植中实现该接口。
 */
public interface MoveHolder {
    void onForceMoveStopped(GameUnit unit, int effectId, boolean finished);
}
