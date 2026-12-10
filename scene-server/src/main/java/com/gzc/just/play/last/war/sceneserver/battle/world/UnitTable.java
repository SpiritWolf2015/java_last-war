package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 单位表：本场战斗唯一的单位实体表，以 objGuid 为主键持有实体引用。
 *
 * <p>容器为普通 {@code HashMap}，只由 battle owner 虚拟线程串行读写，SHALL NOT 加锁或改用
 * 并发容器；跨线程 SHALL 只经 command 通道投递主键。表 SHALL NOT 按容量或空闲时间淘汰实体，
 * 生命周期随战斗创建与整表清空。
 *
 * <p>对外只给只读视图与以主键定位的具名更新方法，SHALL NOT 交出可写容器视图。
 */
public class UnitTable implements InBattleDao {

    private static final Logger LOGGER = LoggerFactory.getLogger(UnitTable.class);

    /** objGuid -> 单位实体引用；数据源内唯一持有者。 */
    private final Map<Long, GameUnit> units = new HashMap<>();

    /**
     * 以主键注册单位；撞号 SHALL 拒绝并保留既有实体。
     *
     * @param unit 待注册单位
     * @return 注册成功返回 true；主键非法或撞号返回 false
     */
    public boolean register(GameUnit unit) {
        if (unit == null || unit.getObjectId() <= 0) {
            return false;
        }
        long id = unit.getObjectId();
        GameUnit previous = units.putIfAbsent(id, unit);
        if (previous != null) {
            LOGGER.error("duplicate unit id rejected, id={}", id);
            return false;
        }
        return true;
    }

    /**
     * 以主键注销单位。
     *
     * @param id 单位主键
     * @return 被移除的实体，不存在时返回 null
     */
    public GameUnit unregister(long id) {
        if (id <= 0) {
            return null;
        }
        return units.remove(id);
    }

    /**
     * 按主键查询只读视图。
     *
     * @param id 单位主键
     * @return 生命态只读视图，不存在时返回 null
     */
    public UnitVitalsView find(long id) {
        if (id <= 0) {
            return null;
        }
        return units.get(id);
    }

    /**
     * 全量只读遍历视图；元素是同一实体实例，SHALL NOT 为字段快照。
     *
     * @return 不可修改的只读视图集合
     */
    public Collection<UnitVitalsView> allOf() {
        return Collections.unmodifiableCollection(new ArrayList<UnitVitalsView>(units.values()));
    }

    /**
     * 具名更新：以主键定位并修改生命态内聚字段组。
     *
     * @param id 单位主键
     * @param currentHealth 当前生命值
     * @param currentMana 当前魔力值
     */
    public void updateVitals(long id, int currentHealth, int currentMana) {
        GameUnit unit = units.get(id);
        if (unit == null) {
            return;
        }
        unit.setCurrentHealth(currentHealth);
        unit.setCurrentMana(currentMana);
    }

    /** 清空本场全部单位实体，由战斗生命周期协调器在既有清理点调用。 */
    public void clear() {
        units.clear();
    }
}
