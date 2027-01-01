package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryAccess;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;

/**
 * 位置坐标的距离与方向计算服务。
 *
 * <p>{@link Position} 是纯数据载体，其几何计算按贫血化判据落在服务层。
 */
@BattleScope
public class PositionService implements InBattleService {

    /** 战斗内值对象构造能力，由编译期图注入。 */
    private final BattleValueFactoryAccess battleValueFactoryAccess;
    @Inject
    public PositionService(BattleValueFactoryAccess battleValueFactoryAccess) {
        this.battleValueFactoryAccess = battleValueFactoryAccess;

    }

    /**
     * 计算到另一个位置的欧氏距离，other 为 null 时返回 0。
     *
     * @param self 起点位置
     * @param other 终点位置，可为 null
     * @return 两点距离，other 为 null 时返回 0
     */
    public double distance(Position self, Position other) {
        if (other == null) {
            return 0;
        }
        double dx = self.getX() - other.getX();
        double dy = self.getY() - other.getY();
        double dz = self.getZ() - other.getZ();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /**
     * 计算指向另一个位置的方向向量，other 为 null 或两点重合时返回零向量。
     *
     * @param self 起点位置
     * @param other 终点位置，可为 null
     * @return 单位方向向量
     */
    public Vector3 directionTo(Position self, Position other) {
        if (other == null) {
            return battleValueFactoryAccess.vector3(0, 0, 0);
        }
        double dx = other.getX() - self.getX();
        double dy = other.getY() - self.getY();
        double dz = other.getZ() - self.getZ();
        double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (dist == 0) {
            return battleValueFactoryAccess.vector3(0, 0, 0);
        }
        return battleValueFactoryAccess.vector3((float) (dx / dist), (float) (dy / dist), (float) (dz / dist));
    }
}
