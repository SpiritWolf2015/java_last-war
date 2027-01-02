package com.gzc.just.play.last.war.sceneserver.process;

import com.gzc.just.play.last.war.sceneserver.ai.AiBehaviorAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleLifecycleAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleOutboundGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BuffManagerFactory;
import com.gzc.just.play.last.war.sceneserver.battle.world.BundleUnitContextAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitTable;
import com.gzc.just.play.last.war.sceneserver.buff.BuffManagerAccess;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.MoveHolder;

/**
 * 进程级单位能力域提供者的无契约全调用面窄接口：由 {@link UnitCapabilityProviderAccess} 承接，
 * 供战斗内 / 进程级持有者替代跨族具体类型引用。
 */
public interface UnitCapabilityProviderAccess {

    void bindBundle(BundleUnitContextAccess bundle);

    void bindBuffManagerFactory(BuffManagerFactory buffManagerFactory);

    void setMoveHolder(GameUnit unit, MoveHolder holder);

    BuffManagerAccess getBuffManager(GameUnit unit);

    AiBehaviorAccess getAiController(GameUnit unit);

    void setAiController(GameUnit unit, AiBehaviorAccess controller);

    BattleLifecycleAccess getLifecycle(GameUnit unit);

    BattleOutboundGateway getOutbound(GameUnit unit);

    MoveHolder getMoveHolder(GameUnit unit);

    UnitTable getUnitTable(GameUnit unit);

}
