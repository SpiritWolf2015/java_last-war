package com.gzc.just.play.last.war.sceneserver.battle.world;

/**
 * 本场能力域集合对 {@code UnitCapabilityProviderAccess} 暴露的无契约窄接口：
 * 在 {@link BattleLifecycleAccess} 与 {@link BattleOutboundGateway} 之上补
 * 单位表只读查询，使进程级提供者不直接持有跨族实现类型。
 */
public interface BundleUnitContextAccess extends BattleLifecycleAccess, BattleOutboundGateway {

    /** 返回本场单位表。 */
    UnitTable getUnitTable();
}
