package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectWriteDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObject;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectQueryDao;

/**
 * 游戏对象的位置/方向派生、距离计算与调试展示服务。
 *
 * <p>{@link GameObject} 是纯数据载体，其基于坐标字段的派生逻辑按贫血化判据落在服务层。
 * 这些方法原为 GameObject 的实例方法、被 GameUnit / Hero / NPC 继承，迁出后调用方
 * SHALL 改调本服务且行为不变。
 */
@BattleScope
public class GameObjectService implements InBattleService, GameObjectAccess {

    /** 战斗内值对象构造能力，由编译期图注入。 */
    private final BattleValueFactoryAccess battleValueFactoryAccess;

    /** 场景对象只读查询 dao，由编译期图注入。 */
    private final ProcessGameObjectQueryDao processGameObjectQueryDao;

    /** 场景对象具名写入 dao，由编译期图注入。 */
    private final GameObjectWriteDao gameObjectWriteDao;

    /** 由编译期图构造。 */
    @Inject
    public GameObjectService(ProcessGameObjectQueryDao processGameObjectQueryDao,
        GameObjectWriteDao gameObjectWriteDao, BattleValueFactoryAccess battleValueFactoryAccess) {
        this.battleValueFactoryAccess = battleValueFactoryAccess;

        this.processGameObjectQueryDao = processGameObjectQueryDao;
        this.gameObjectWriteDao = gameObjectWriteDao;
    }

    /**
     * 由 posX/Y/Z 组装位置对象。
     *
     * @param obj 游戏对象
     * @return 当前位置
     */
    public Position getPosition(GameObject obj) {
        return battleValueFactoryAccess.position(
            processGameObjectQueryDao.queryPosX(obj),
            processGameObjectQueryDao.queryPosY(obj),
            processGameObjectQueryDao.queryPosZ(obj));
    }

    /**
     * 把位置拆解写入 posX/Y/Z。
     *
     * @param obj 游戏对象
     * @param position 目标位置
     */
    public void setPosition(GameObject obj, Position position) {
        gameObjectWriteDao.setPosX(obj, position.getX());
        gameObjectWriteDao.setPosY(obj, position.getY());
        gameObjectWriteDao.setPosZ(obj, position.getZ());
    }

    /**
     * 由 directionX/Y/Z 组装方向向量。
     *
     * @param obj 游戏对象
     * @return 当前方向
     */
    public Vector3 getDirection(GameObject obj) {
        return battleValueFactoryAccess.vector3(
            processGameObjectQueryDao.queryDirectionX(obj),
            processGameObjectQueryDao.queryDirectionY(obj),
            processGameObjectQueryDao.queryDirectionZ(obj));
    }

    /**
     * 把方向向量拆解写入 directionX/Y/Z。
     *
     * @param obj 游戏对象
     * @param direction 目标方向
     */
    public void setDirection(GameObject obj, Vector3 direction) {
        gameObjectWriteDao.setDirectionX(obj, (float) direction.getX());
        gameObjectWriteDao.setDirectionY(obj, (float) direction.getY());
        gameObjectWriteDao.setDirectionZ(obj, (float) direction.getZ());
    }

    /**
     * 计算两个游戏对象之间的欧氏距离。
     *
     * @param self 源对象
     * @param other 目标对象
     * @return 两点距离
     */
    public double getDistance(GameObject self, GameObject other) {
        double dx = processGameObjectQueryDao.queryPosX(self) - processGameObjectQueryDao.queryPosX(other);
        double dy = processGameObjectQueryDao.queryPosY(self) - processGameObjectQueryDao.queryPosY(other);
        double dz = processGameObjectQueryDao.queryPosZ(self) - processGameObjectQueryDao.queryPosZ(other);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /**
     * 调试展示串，格式与原 {@code GameObject.getDebugString()} 一致。
     *
     * @param obj 游戏对象
     * @return 含关键字段的展示串
     */
    public String getDebugString(GameObject obj) {
        return String.format("GameObject{id=%d, type=%s, camp=%s, pos=(%f,%f,%f), active=%b, destroyed=%b}",
            processGameObjectQueryDao.queryObjectId(obj),
            processGameObjectQueryDao.queryObjectType(obj),
            processGameObjectQueryDao.queryCamp(obj),
            processGameObjectQueryDao.queryPosX(obj),
            processGameObjectQueryDao.queryPosY(obj),
            processGameObjectQueryDao.queryPosZ(obj),
            processGameObjectQueryDao.queryActive(obj), processGameObjectQueryDao.queryDestroyed(obj));
    }

    /**
     * toString 等价展示串，等价于 {@link #getDebugString(GameObject)}。
     *
     * @param obj 游戏对象
     * @return 含关键字段的展示串
     */
    public String toDebugString(GameObject obj) {
        return getDebugString(obj);
    }

    /**
     * 是否活跃：激活且未销毁（等价于原 {@code isAlive()}）。
     *
     * @param obj 游戏对象
     * @return 活跃返回 true
     */
    public boolean isAlive(GameObject obj) {
        return processGameObjectQueryDao.queryActive(obj) && !processGameObjectQueryDao.queryDestroyed(obj);
    }
}
