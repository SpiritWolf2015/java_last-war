package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.Vector3Access;
import com.gzc.just.play.last.war.sceneserver.battle.world.Vector3WriteDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;

/**
 * 三维向量的运算与调试展示服务。
 *
 * <p>{@link Vector3} 是纯数据载体，其向量运算与格式化展示按贫血化判据落在服务层。
 * 返回新对象的运算 SHALL NOT 修改入参；{@code normalize} 为唯一的原地修改入口。
 */
@BattleScope
public class Vector3Service implements InBattleService, Vector3Access {

    /** 战斗内值对象构造能力，由编译期图注入。 */
    private final BattleValueFactoryAccess battleValueFactoryAccess;

    /** 向量 pojo 的 dao 具名写入入口，由编译期图注入。 */
    private final Vector3WriteDao vector3WriteDao;
    @Inject
    public Vector3Service(Vector3WriteDao vector3WriteDao, BattleValueFactoryAccess battleValueFactoryAccess) {
        this.battleValueFactoryAccess = battleValueFactoryAccess;

        this.vector3WriteDao = vector3WriteDao;
    }

    /**
     * 向量加法，返回新对象；other 为 null 时返回自身副本。
     *
     * @param self 源向量
     * @param other 加数，可为 null
     * @return 相加结果
     */
    public Vector3 add(Vector3 self, Vector3 other) {
        if (other == null) {
            return battleValueFactoryAccess.vector3(self.getX(), self.getY(), self.getZ());
        }
        return battleValueFactoryAccess.vector3(self.getX() + other.getX(),
            self.getY() + other.getY(), self.getZ() + other.getZ());
    }

    /**
     * 向量减法，返回新对象；other 为 null 时返回自身副本。
     *
     * @param self 源向量
     * @param other 减数，可为 null
     * @return 相减结果
     */
    public Vector3 subtract(Vector3 self, Vector3 other) {
        if (other == null) {
            return battleValueFactoryAccess.vector3(self.getX(), self.getY(), self.getZ());
        }
        return battleValueFactoryAccess.vector3(self.getX() - other.getX(),
            self.getY() - other.getY(), self.getZ() - other.getZ());
    }

    /**
     * 向量点积，other 为 null 时返回 0。
     *
     * @param self 源向量
     * @param other 另一个向量，可为 null
     * @return 点积
     */
    public double dot(Vector3 self, Vector3 other) {
        if (other == null) {
            return 0.0;
        }
        return self.getX() * other.getX()
            + self.getY() * other.getY()
            + self.getZ() * other.getZ();
    }

    /**
     * 向量叉积，other 为 null 时返回零向量。
     *
     * @param self 源向量
     * @param other 另一个向量，可为 null
     * @return 叉积结果
     */
    public Vector3 cross(Vector3 self, Vector3 other) {
        if (other == null) {
            return battleValueFactoryAccess.vector3(0.0, 0.0, 0.0);
        }
        return battleValueFactoryAccess.vector3(
            self.getY() * other.getZ() - self.getZ() * other.getY(),
            self.getZ() * other.getX() - self.getX() * other.getZ(),
            self.getX() * other.getY() - self.getY() * other.getX());
    }

    /**
     * 按 float 标量缩放，返回新对象。
     *
     * @param self 源向量
     * @param scalar 缩放系数
     * @return 缩放结果
     */
    public Vector3 scale(Vector3 self, float scalar) {
        return battleValueFactoryAccess.vector3(self.getX() * scalar, self.getY() * scalar, self.getZ() * scalar);
    }

    /**
     * 按 float 标量相乘，等价于 {@link #scale(Vector3, float)}。
     *
     * @param self 源向量
     * @param scalar 缩放系数
     * @return 相乘结果
     */
    public Vector3 multiply(Vector3 self, float scalar) {
        return scale(self, scalar);
    }

    /**
     * 按 double 标量相乘，返回新对象。
     *
     * @param self 源向量
     * @param scalar 缩放系数
     * @return 相乘结果
     */
    public Vector3 multiply(Vector3 self, double scalar) {
        return battleValueFactoryAccess.vector3(self.getX() * scalar, self.getY() * scalar, self.getZ() * scalar);
    }

    /**
     * 返回标准化后的新向量，不修改入参。
     *
     * @param self 源向量
     * @return 单位向量
     */
    public Vector3 normalized(Vector3 self) {
        Vector3 v = battleValueFactoryAccess.vector3(self.getX(), self.getY(), self.getZ());
        normalize(v);
        return v;
    }

    /**
     * 获取向量长度。
     *
     * @param self 源向量
     * @return 向量长度
     */
    public double length(Vector3 self) {
        return Math.sqrt(self.getX() * self.getX()
            + self.getY() * self.getY()
            + self.getZ() * self.getZ());
    }

    /**
     * 原地标准化：长度大于 0 时把各分量除以长度。
     *
     * @param self 待修改的向量
     */
    public void normalize(Vector3 self) {
        double len = length(self);
        if (len > 0) {
            vector3WriteDao.setX(self, self.getX() / len);
            vector3WriteDao.setY(self, self.getY() / len);
            vector3WriteDao.setZ(self, self.getZ() / len);
        }
    }

    /**
     * 计算与另一个向量的夹角（弧度），other 为 null 或存在零向量时返回 0。
     *
     * @param self 源向量
     * @param other 另一个向量，可为 null
     * @return 夹角弧度
     */
    public double angleTo(Vector3 self, Vector3 other) {
        if (other == null) {
            return 0.0;
        }
        double len1 = length(self);
        double len2 = length(other);
        if (len1 <= 0.0 || len2 <= 0.0) {
            return 0.0;
        }
        double cos = dot(self, other) / (len1 * len2);
        cos = Math.max(-1.0, Math.min(1.0, cos));
        return Math.acos(cos);
    }

    /**
     * 调试展示串，格式与原 {@code Vector3.toString()} 保持一致。
     *
     * @param self 源向量
     * @return 含三个分量的展示串
     */
    public String toDebugString(Vector3 self) {
        return String.format("Vector3{x=%.2f, y=%.2f, z=%.2f}",
            self.getX(), self.getY(), self.getZ());
    }
}
