package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Collection;
import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 本场战斗统一数据源门面：唯一对外收口实体注册、注销、只读查询与具名更新。
 *
 * <p>门面 SHALL 只做路由与单行委托，SHALL NOT 持有第二份状态容器或承载业务算法；实体引用
 * 由各 {@code *Table} 以普通容器持有。门面与表同为 {@code @BattleScope}，跨战斗不共享，
 * SHALL NOT 提供按战斗标识反查其它战斗实例的入口。
 *
 * <p>查询只给只读视图、变更只给以主键定位的具名更新入口；业务侧 SHALL NOT 直接写实体，
 * 更新即时生效且 SHALL NOT 要求额外写回。
 */
@BattleScope
public class BattleDataSource implements InBattleDao {

    /** 单位表：本门面当前路由的唯一实体表，后续表类按能力域逐个接入。 */
    private final UnitTable unitTable;

    /** 玩家绑定表：承载玩家级运行态，随战斗生命周期一同清空。 */
    private final PlayerBindingTable playerBindingTable;

    /**
     * @param unitTable 由图提供的本场单位表
     * @param playerBindingTable 由图提供的本场玩家绑定表
     */
    @Inject
    public BattleDataSource(UnitTable unitTable, PlayerBindingTable playerBindingTable) {
        this.unitTable = unitTable;
        this.playerBindingTable = playerBindingTable;
    }

    /**
     * 按主键查询单位只读视图。
     *
     * @param id 单位主键
     * @return 生命态只读视图，不存在时返回 null
     */
    public UnitVitalsView find(long id) {
        return unitTable.find(id);
    }

    /**
     * 全量只读遍历单位视图。
     *
     * @return 不可修改的只读视图集合
     */
    public Collection<UnitVitalsView> allOf() {
        return unitTable.allOf();
    }

    /**
     * 注册单位实体。
     *
     * @param unit 待注册单位
     * @return 注册成功返回 true；主键非法或撞号返回 false
     */
    public boolean register(GameUnit unit) {
        return unitTable.register(unit);
    }

    /**
     * 以主键注销单位。
     *
     * @param id 单位主键
     */
    public void unregister(long id) {
        unitTable.unregister(id);
    }

    /**
     * 具名更新：以主键定位单位并修改生命态内聚字段组。
     *
     * @param id 单位主键
     * @param currentHealth 当前生命值
     * @param currentMana 当前魔力值
     */
    public void updateVitals(long id, int currentHealth, int currentMana) {
        unitTable.updateVitals(id, currentHealth, currentMana);
    }

    /** 清空本场全部实体与玩家级状态；由既有生命周期清理点调用，不改变 tick 时序。 */
    public void clear() {
        unitTable.clear();
        playerBindingTable.clear();
    }
}
