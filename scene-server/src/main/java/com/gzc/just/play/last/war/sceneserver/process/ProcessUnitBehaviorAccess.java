package com.gzc.just.play.last.war.sceneserver.process;

import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitBehaviorAccess;

/**
 * 进程级单位行为 service 的具名窄接口：在 {@link BattleUnitBehaviorAccess} 调用面上
 * 标明「由图绑定到本场 ProcessService 实例」，避免战斗内承载者跨族引用实现类型。
 */
public interface ProcessUnitBehaviorAccess extends BattleUnitBehaviorAccess {
}
