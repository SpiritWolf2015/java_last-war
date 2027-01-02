package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Collection;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.UnitSkillManagerAccess;
import com.gzc.just.play.last.war.sceneserver.process.UnitStatusEffectAccess;

/**
 * 战斗单位查询（只读）：面向「只需要按 objguid 找单位 / 取单位组件」的调用方。
 *
 * <p>动机：实测运行时对象与战斗 service 对 battle 根对象的调用里，单位表占最大一块
 * （静态层 108 处中 `getUnit` / `getAllUnits` / `getSkillManager` /
 * `getStatusEffectManager` / `getUnitRegistry` 合计 51 处，其中机器人行为树节点 35 处）。
 * 这些调用全部是**只读查询**，用一个 4 方法接口即可表达，调用方不必看到整个战斗根对象。
 *
 * <p>写入能力（`registerUnit` / `unregisterUnit`）不在本接口内：
 * 单位生命周期归 {@link BattleWorldLifecycleService} 收口，保持本接口只读以免被滥用。
 *
 * <p>实现方：{@link UnitRegistry}（权威实现）与
 * {@link com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession}（门面转发）。
 */
public interface BattleUnitLookup {

    /**
     * 按 objguid 查单位。
     *
     * @param objGuid 单位 objguid
     * @return 单位；不存在时返回 null
     */
    GameUnit getUnit(long objGuid);

    /**
     * 返回战斗内全部存活单位。
     *
     * @return 单位集合
     */
    Collection<GameUnit> getAllUnits();

    /**
     * 取单位的技能管理器。
     *
     * @param objGuid 单位 objguid
     * @return 技能管理器；不存在时返回 null
     */
    UnitSkillManagerAccess getSkillManager(long objGuid);

    /**
     * 取单位的状态效果管理器。
     *
     * @param objGuid 单位 objguid
     * @return 状态效果管理器；不存在时返回 null
     */
    UnitStatusEffectAccess getStatusEffectManager(long objGuid);
}
