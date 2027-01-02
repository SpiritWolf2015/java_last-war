package com.gzc.just.play.last.war.sceneserver.process;

import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCombatAccess;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 进程级单位战斗 service 的具名窄接口：在 {@link BattleCombatAccess} 调用面上
 * 标明「由图绑定到本场 ProcessService 实例」，避免战斗内承载者跨族引用实现类型。
 */
public interface ProcessUnitCombatAccess extends BattleCombatAccess {

    /** 进入复活状态并登记结束时间。 */
    void beginReliving(GameUnit unit, long reliveEndTimeMillis);

    /** 结束复活状态并清空结束时间。 */
    void endReliving(GameUnit unit);
}
