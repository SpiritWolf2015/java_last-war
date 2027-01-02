package com.gzc.just.play.last.war.sceneserver.process;

import java.util.Map;
import javax.inject.Inject;

import com.gzc.just.play.last.war.common.layer.process.ProcessDao;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.PlayerBindingAccess;

/**
 * 玩家与英雄/锁定目标等索引管理。
 *
 * <p>本类 SHALL NOT 再持有状态容器：玩家级运行态统一由 dao 层内存表持有
 * （经 {@link PlayerBindingAccess} 窄接口访问），本类只做既有窄接口
 * {@link BattlePlayerLookup} 的薄转发。
 *
 * <p>容器为普通 HashMap（对齐 C++ battle 逻辑层无锁），所有读写 SHALL 发生在 battle 线程；
 * 外部线程写入 SHALL 经 battle command 通道，不得依赖并发容器兜底。
 */
@BattleScope
public class PlayerRegistry implements BattlePlayerLookup, ProcessDao, PlayerAiRobotAccess {

    /** 本场唯一的玩家级状态表，装配期注入。 */
    private final PlayerBindingAccess table;

    /**
     * @param table 由图提供的本场玩家绑定表
     */
    @Inject
    public PlayerRegistry(PlayerBindingAccess table) {
        this.table = table;
    }

    /**
     * 返回玩家 guid -> 英雄 objguid 的只读映射（用于把输入消息路由到战斗实体）。
     *
     * @return 不可修改的绑定映射
     */
    public Map<Long, Long> getPlayerToHeroObjGuidMap() {
        return table.allOf();
    }

    /**
     * 按玩家主键移除绑定与玩家级标记。
     *
     * @param playerGuid 玩家 guid
     */
    public void removePlayer(long playerGuid) {
        table.unbind(playerGuid);
    }

    /**
     * 具名更新：绑定玩家与英雄 objguid。
     *
     * @param playerGuid 玩家 guid
     * @param heroObjGuid 英雄 objguid，0 用于 OB / 旁观者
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
     * 标记玩家是否为 OB / 旁观者。
     *
     * @param playerGuid 玩家 guid
     * @param isObserver 是否为 OB
     */
    public void setObserver(long playerGuid, boolean isObserver) {
        table.setObserver(playerGuid, isObserver);
    }

    /**
     * 返回玩家是否为 OB / 旁观者。
     *
     * @param playerGuid 玩家 guid
     * @return 是 OB 时返回 true
     */
    public boolean isObserver(long playerGuid) {
        return table.isObserver(playerGuid);
    }

    /**
     * 返回玩家是否为 OB / 旁观者（{@link BattlePlayerLookup} 接口方法）。
     *
     * @param playerGuid 玩家 guid
     * @return 是 OB 时返回 true
     */
    @Override
    public boolean isPlayerObserver(long playerGuid) {
        return isObserver(playerGuid);
    }

    /**
     * 标记玩家是否为 AI 机器人。
     *
     * @param playerGuid 玩家 guid
     * @param isAiRobot 是否为 AI 机器人
     */
    public void setAiRobot(long playerGuid, boolean isAiRobot) {
        table.setAiRobot(playerGuid, isAiRobot);
    }

    /**
     * 返回玩家是否被标记为 AI 机器人。
     *
     * @param playerGuid 玩家 guid
     * @return 被标记为 AI 机器人时返回 true
     */
    public boolean isAiRobot(long playerGuid) {
        return table.isAiRobot(playerGuid);
    }
}
