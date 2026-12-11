package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;

/**
 * 玩家绑定表：以 playerGuid 为主键持有「玩家 -> 英雄 objguid」的战斗内绑定。
 *
 * <p>容器为普通 {@code HashMap}，只由 battle owner 虚拟线程串行读写，SHALL NOT 加锁或改用
 * 并发容器；不按容量或空闲时间淘汰绑定，生命周期随战斗创建与整表清空。对外只给只读视图与
 * 以主键定位的具名更新方法，SHALL NOT 交出可写容器视图。
 */
public class PlayerBindingTable implements InBattleDao {

    /** playerGuid -> 英雄 objguid；0 表示 OB / 无可控英雄。 */
    private final Map<Long, Long> bindings = new HashMap<>();

    /**
     * 具名更新：绑定玩家与英雄 objguid。
     *
     * @param playerGuid 玩家主键
     * @param heroObjGuid 英雄 objguid，0 表示 OB
     */
    public void bind(long playerGuid, long heroObjGuid) {
        if (playerGuid <= 0) {
            return;
        }
        bindings.put(playerGuid, heroObjGuid);
    }

    /**
     * 以主键注销绑定。
     *
     * @param playerGuid 玩家主键
     * @return 被移除的英雄 objguid，不存在时返回 null
     */
    public Long unbind(long playerGuid) {
        if (playerGuid <= 0) {
            return null;
        }
        return bindings.remove(playerGuid);
    }

    /**
     * 按主键查询绑定值。
     *
     * @param playerGuid 玩家主键
     * @return 英雄 objguid，不存在时返回 null
     */
    public Long find(long playerGuid) {
        if (playerGuid <= 0) {
            return null;
        }
        return bindings.get(playerGuid);
    }

    /**
     * 全量只读绑定视图。
     *
     * @return 不可修改的绑定映射
     */
    public Map<Long, Long> allOf() {
        return Collections.unmodifiableMap(bindings);
    }

    /** 清空本场全部绑定，由战斗生命周期协调器在既有清理点调用。 */
    public void clear() {
        bindings.clear();
    }
}
