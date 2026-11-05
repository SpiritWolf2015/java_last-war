package com.gzc.just.play.last.war.sceneserver.battle.target;

import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 对齐 C++ `CSSGameUnit::GetHateLevel`：为无锁定目标时的自动选敌提供类型优先级。
 */
public interface HatePolicy {

    int getHateLevel(BattleUnitSpaceLookup session, GameUnit self, GameUnit enemy);
}
