package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;

/**
 * 玩家绑定表：以 playerGuid 为主键持有「玩家 -> 英雄 objguid」的战斗内绑定。
 *
 * <p>容器为普通 {@code HashMap}，只由 battle owner 虚拟线程串行读写，SHALL NOT 加锁或改用
 * 并发容器；不按容量或空闲时间淘汰绑定，生命周期随战斗创建与整表清空。对外只给只读视图与
 * 以主键定位的具名更新方法，SHALL NOT 交出可写容器视图。
 */
@BattleScope
public class PlayerBindingTable implements InBattleDao, PlayerBindingAccess {
    @Inject
    public PlayerBindingTable() {
    }

    /** playerGuid -> 英雄 objguid；0 表示 OB / 无可控英雄。 */
    private final Map<Long, Long> bindings = new HashMap<>();

    /** 英雄 objguid -> 玩家 guid，供从单位反查玩家。 */
    private final Map<Long, Long> reverseBindings = new HashMap<>();

    /** 玩家 guid -> 是否 OB / 旁观者。 */
    private final Map<Long, Boolean> observers = new HashMap<>();

    /** 玩家 guid -> 是否 AI 机器人。 */
    private final Map<Long, Boolean> aiRobots = new HashMap<>();

    /** 英雄 objguid -> 英雄运行时快照。 */
    private final Map<Long, HeroRuntime> heroRuntimes = new HashMap<>();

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
        Long oldHero = bindings.put(playerGuid, heroObjGuid);
        if (oldHero != null && oldHero > 0 && oldHero != heroObjGuid) {
            reverseBindings.remove(oldHero, playerGuid);
        }
        if (heroObjGuid > 0) {
            reverseBindings.put(heroObjGuid, playerGuid);
        }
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
        Long heroObjGuid = bindings.remove(playerGuid);
        observers.remove(playerGuid);
        aiRobots.remove(playerGuid);
        if (heroObjGuid != null && heroObjGuid > 0) {
            reverseBindings.remove(heroObjGuid, playerGuid);
        }
        return heroObjGuid;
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

    /**
     * 按英雄 objguid 反查玩家主键。
     *
     * @param heroObjGuid 英雄 objguid
     * @return 玩家 guid，不存在时返回 null
     */
    public Long resolveByHero(long heroObjGuid) {
        return heroObjGuid <= 0 ? null : reverseBindings.get(heroObjGuid);
    }

    /**
     * 具名更新 OB / 旁观者标记。
     *
     * @param playerGuid 玩家主键
     * @param observer 是否 OB
     */
    public void setObserver(long playerGuid, boolean observer) {
        if (playerGuid <= 0) {
            return;
        }
        if (observer) {
            observers.put(playerGuid, Boolean.TRUE);
            return;
        }
        observers.remove(playerGuid);
    }

    /**
     * 查询玩家是否 OB / 旁观者。
     *
     * @param playerGuid 玩家主键
     * @return 是 OB 时返回 true
     */
    public boolean isObserver(long playerGuid) {
        return playerGuid > 0 && Boolean.TRUE.equals(observers.get(playerGuid));
    }

    /**
     * 具名更新 AI 机器人标记。
     *
     * @param playerGuid 玩家主键
     * @param aiRobot 是否 AI 机器人
     */
    public void setAiRobot(long playerGuid, boolean aiRobot) {
        if (playerGuid <= 0) {
            return;
        }
        if (aiRobot) {
            aiRobots.put(playerGuid, Boolean.TRUE);
            return;
        }
        aiRobots.remove(playerGuid);
    }

    /**
     * 查询玩家是否为 AI 机器人。
     *
     * @param playerGuid 玩家主键
     * @return 是 AI 机器人时返回 true
     */
    public boolean isAiRobot(long playerGuid) {
        return playerGuid > 0 && Boolean.TRUE.equals(aiRobots.get(playerGuid));
    }

    /**
     * 具名更新英雄运行时快照。
     *
     * @param heroObjGuid 英雄 objguid
     * @param camp 阵营
     * @param heroTypeId 英雄类型
     * @param x 出生 X
     * @param z 出生 Z
     * @param angle 出生朝向
     */
    public void initHeroRuntime(long heroObjGuid, int camp, int heroTypeId, int x, int z, int angle) {
        if (heroObjGuid <= 0) {
            return;
        }
        heroRuntimes.put(heroObjGuid, new HeroRuntime(heroObjGuid, camp, heroTypeId, x, z, angle));
    }

    /**
     * 具名更新英雄运行时位置。
     *
     * @param heroObjGuid 英雄 objguid
     * @param x 当前 X
     * @param z 当前 Z
     * @param angle 当前朝向
     */
    public void updateHeroPos(long heroObjGuid, int x, int z, int angle) {
        HeroRuntime runtime = heroRuntimes.get(heroObjGuid);
        if (runtime != null) {
            runtime.setPos(x, z, angle);
        }
    }

    /**
     * 按主键查询英雄运行时快照。
     *
     * @param heroObjGuid 英雄 objguid
     * @return 运行时快照，不存在时返回 null
     */
    public HeroRuntime getHeroRuntime(long heroObjGuid) {
        return heroObjGuid <= 0 ? null : heroRuntimes.get(heroObjGuid);
    }

    /**
     * 以主键注销英雄运行时快照。
     *
     * @param heroObjGuid 英雄 objguid
     */
    public void clearHeroRuntime(long heroObjGuid) {
        heroRuntimes.remove(heroObjGuid);
    }

    /**
     * 全量英雄运行时只读视图。
     *
     * @return 不可修改的运行时集合
     */
    public Collection<HeroRuntime> allHeroRuntimes() {
        return Collections.unmodifiableCollection(new ArrayList<>(heroRuntimes.values()));
    }

    /** 清空本场全部玩家级状态，由战斗生命周期协调器在既有清理点调用。 */
    public void clear() {
        bindings.clear();
        reverseBindings.clear();
        observers.clear();
        aiRobots.clear();
        heroRuntimes.clear();
    }
}
