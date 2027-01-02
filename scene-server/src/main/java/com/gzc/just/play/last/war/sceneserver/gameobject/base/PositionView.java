package com.gzc.just.play.last.war.sceneserver.gameobject.base;

/**
 * 坐标只读视图（无契约）：供跨契约族只读持有路径点，
 * SHALL NOT 声明三套作用域契约，SHALL NOT 改动 {@link Position} 的
 * InBattlePojo 契约声明与第 3 步基线。
 */
public interface PositionView {

    /** X 坐标。 */
    double getX();

    /** Y 坐标。 */
    double getY();

    /** Z 坐标。 */
    double getZ();
}
