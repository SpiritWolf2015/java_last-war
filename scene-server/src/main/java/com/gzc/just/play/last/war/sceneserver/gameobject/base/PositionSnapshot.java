package com.gzc.just.play.last.war.sceneserver.gameobject.base;

/**
 * 坐标只读快照：构造期从 {@link Position} 复制三个坐标值，
 * 供进程级配置管理器以 {@link PositionView} 形态只读持有路径点。
 */
public final class PositionSnapshot implements PositionView {

    private final double x;

    private final double y;

    private final double z;

    /** 从坐标值对象构造只读快照。 */
    public PositionSnapshot(Position source) {
        this(source.getX(), source.getY(), source.getZ());
    }

    /** 从三个坐标值构造只读快照。 */
    public PositionSnapshot(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override
    public double getX() {
        return x;
    }

    @Override
    public double getY() {
        return y;
    }

    @Override
    public double getZ() {
        return z;
    }

    /** 还原为坐标值对象，供既有查询接口逐字保持返回类型。 */
    public Position toPosition() {
        return new Position(x, y, z);
    }
}
