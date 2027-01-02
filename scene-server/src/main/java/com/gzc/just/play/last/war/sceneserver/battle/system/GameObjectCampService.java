package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameObjectCampQueryDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;

/**
 * 阵营编码的查找服务。
 *
 * <p>{@link GameObjectCamp} 是纯数据枚举，其查找逻辑按贫血化判据落在服务层。
 */
@BattleScope
public class GameObjectCampService implements InBattleService {
    /** pojo 具名入口，由编译期图注入。 */
    private final GameObjectCampQueryDao gameObjectCampQueryDao;

    @Inject
    public GameObjectCampService(GameObjectCampQueryDao gameObjectCampQueryDao) {
        this.gameObjectCampQueryDao = gameObjectCampQueryDao;
    }

    /**
     * 根据阵营编码获取阵营，对齐 C++ {@code eGOCamp_AllPeace = 0} 的默认值。
     *
     * @param code 阵营编码
     * @return 对应的阵营，未找到返回 {@link GameObjectCamp#ALL_PEACE}
     */
    public GameObjectCamp fromCode(int code) {
        for (GameObjectCamp camp : GameObjectCamp.values()) {
            if (gameObjectCampQueryDao.getCode(camp) == code) {
                return camp;
            }
        }
        return GameObjectCamp.ALL_PEACE;
    }
}
