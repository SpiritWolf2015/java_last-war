package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Collection;
import java.util.Map;
import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.process.PlayerAiRobotAccess;

/**
 * 玩家运行态 / 英雄运行态服务。
 *
 * <p>职责边界：只做既有调用面的薄转发，SHALL NOT 再持有状态容器——玩家 guid 与英雄 objguid
 * 的双向绑定、OB / AI 标记与英雄运行时快照统一由 {@link PlayerBindingTable}（dao 层内存表）持有。
 *
 * <p>容器为普通 {@code HashMap}：本类状态只被 battle owner 线程读写，外部线程写入 SHALL 经
 * battle command 通道，不得依赖并发容器兜底。
 */
@BattleScope
public class BattlePlayerRuntimeService implements InBattleService {

    /** 本场唯一的玩家级状态表，装配期注入。 */
    private final PlayerBindingTable table;

    /** 既有窄接口承载者，由图构造并在装配期绑定，与表共享同一实例。 */
    private PlayerAiRobotAccess playerRegistry;

    /**
     * @param table 由图提供的本场玩家绑定表
     */
    @Inject
    public BattlePlayerRuntimeService(PlayerBindingTable table) {
        this.table = table;
    }

    /** 装配期绑定由图构造的玩家注册表，避免手写 new 与图环。 */
    public void bindPlayerRegistry(PlayerAiRobotAccess playerRegistry) {
        this.playerRegistry = playerRegistry;
    }

    /**
     * 返回既有玩家查询窄接口承载者。
     *
     * @return 玩家注册表
     */
    public PlayerAiRobotAccess getPlayerRegistry() {
        return playerRegistry;
    }

    /**
     * 返回玩家 guid -> 英雄 objguid 的只读映射。
     *
     * @return 不可修改的绑定映射
     */
    public Map<Long, Long> getPlayerToHeroObjGuidMap() {
        return table.allOf();
    }

    /**
     * 按玩家主键移除绑定、标记与英雄运行时快照。
     *
     * @param playerGuid 玩家 guid
     */
    public void removePlayer(long playerGuid) {
        Long heroObjGuid = table.unbind(playerGuid);
        if (heroObjGuid != null && heroObjGuid > 0) {
            table.clearHeroRuntime(heroObjGuid);
        }
    }

    /**
     * 具名更新：绑定玩家与英雄 objguid。
     *
     * @param playerGuid 玩家 guid
     * @param heroObjGuid 英雄 objguid
     */
    public void bindPlayerHeroObjGuid(long playerGuid, long heroObjGuid) {
        table.bind(playerGuid, heroObjGuid);
    }

    /**
     * 按玩家主键查英雄 objguid。
     *
     * @param playerGuid 玩家 guid
     * @return 英雄 objguid，不存在时返回 null
     */
    public Long getPlayerHeroObjGuid(long playerGuid) {
        return table.find(playerGuid);
    }

    /**
     * 按英雄 objguid 反查玩家 guid。
     *
     * @param heroObjGuid 英雄 objguid
     * @return 玩家 guid，不存在时返回 null
     */
    public Long resolvePlayerGuidByHeroObjGuid(long heroObjGuid) {
        return table.resolveByHero(heroObjGuid);
    }

    /**
     * 具名更新 OB / 旁观者标记。
     *
     * @param playerGuid 玩家 guid
     * @param isObserver 是否为 OB
     */
    public void setPlayerObserver(long playerGuid, boolean isObserver) {
        table.setObserver(playerGuid, isObserver);
    }

    /**
     * 返回玩家是否为 OB / 旁观者。
     *
     * @param playerGuid 玩家 guid
     * @return 是 OB 时返回 true
     */
    public boolean isPlayerObserver(long playerGuid) {
        return table.isObserver(playerGuid);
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
        table.initHeroRuntime(heroObjGuid, camp, heroTypeId, x, z, angle);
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
        table.updateHeroPos(heroObjGuid, x, z, angle);
    }

    /**
     * 按主键查询英雄运行时快照。
     *
     * @param heroObjGuid 英雄 objguid
     * @return 运行时快照，不存在时返回 null
     */
    public HeroRuntime getHeroRuntime(long heroObjGuid) {
        return table.getHeroRuntime(heroObjGuid);
    }

    /**
     * 全量英雄运行时只读视图。
     *
     * @return 不可修改的运行时集合
     */
    public Collection<HeroRuntime> getAllHeroRuntimes() {
        return table.allHeroRuntimes();
    }
}
