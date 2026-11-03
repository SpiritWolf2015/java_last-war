package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Map;

/**
 * 玩家 ↔ 英雄映射查询（只读）：面向「需要在玩家 guid 与英雄 objguid 之间换算」的调用方。
 *
 * <p>动机：实测战斗 service 与行为树节点对 battle 根对象的调用里，玩家映射占一块
 * （`getPlayerRegistry()` 22 处、`getPlayerHeroObjGuid` 14 处、`resolvePlayerGuidByHeroObjGuid` 9 处、
 * `isPlayerObserver` 7 处）。其中 `getPlayerRegistry()` 属于「拿句柄」，
 * 调用方真正要的是 `getPlayerToHeroObjGuidMap()` 与 `isObserver(...)`。
 *
 * <p>写入能力（`bindPlayerHeroObjGuid` / `removePlayer` / `setObserver` / `setAiRobot`）不在本接口内：
 * 玩家绑定与离场清理归 {@link BattlePlayerMembershipService} 与
 * {@link com.gzc.just.play.last.war.sceneserver.battle.system.RobotAiSystem} 收口。
 *
 * <p>实现方：{@link PlayerRegistry}（权威实现）与
 * {@link com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession}（门面转发）。
 */
public interface BattlePlayerLookup {

    /**
     * 按玩家 guid 取其英雄 objguid。
     *
     * @param playerGuid 玩家 guid
     * @return 英雄 objguid；未绑定时返回 null
     */
    Long getPlayerHeroObjGuid(long playerGuid);

    /**
     * 按英雄 objguid 反查其玩家 guid。
     *
     * <p>调用方若已持有 {@link com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero} 对象，
     * 应优先用 {@code hero.getUserId()}（对齐 C++ {@code CSSHero} 持有所属玩家），不要走本方法反查。
     *
     * @param heroObjGuid 英雄 objguid
     * @return 玩家 guid；未绑定时返回 null
     */
    Long resolvePlayerGuidByHeroObjGuid(long heroObjGuid);

    /**
     * 返回玩家是否为 OB / 旁观者。
     *
     * @param playerGuid 玩家 guid
     * @return 是 OB 时返回 true
     */
    boolean isPlayerObserver(long playerGuid);

    /**
     * 返回「玩家 guid → 英雄 objguid」映射。
     *
     * <p>只读视图：调用方 SHALL NOT 修改返回的 Map。
     *
     * @return 玩家到英雄的映射
     */
    Map<Long, Long> getPlayerToHeroObjGuidMap();
}
