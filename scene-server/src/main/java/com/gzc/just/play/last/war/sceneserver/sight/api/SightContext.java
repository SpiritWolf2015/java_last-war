package com.gzc.just.play.last.war.sceneserver.sight.api;

import java.util.Objects;
import java.util.function.LongSupplier;

import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.sight.notify.SightNotifyService;

/**
 * 视野运行时上下文。
 * <p>
 * 目标：为 `ISSightLight` / `ISSightObject` 提供 battle 线程内的统一访问入口，
 * 按能力域分别持有窄接口，避免把战斗根对象、registry、当前 tick 时间等依赖
 * 直接散落到每个实现类字段中。
 */
public final class SightContext {

    /** 玩家查询能力：按能力域注入，替代聚合契约。 */
    private final BattlePlayerLookup playerLookup;

    /** 配置查询能力：按能力域注入，替代聚合契约。 */
    private final BattleConfigLookup configLookup;

    /** 战斗运行态能力：按能力域注入，替代聚合契约。 */
    private final BattleIdentityAccess identity;

    /** 效果链能力：提供 SightSystem 句柄，按能力域注入。 */
    private final BattleEffectChainAccess effectChain;

    private final LongSupplier nowMillisSupplier;

    private final UnitRegistry unitRegistry;

    public SightContext(BattlePlayerLookup playerLookup, BattleConfigLookup configLookup,
        BattleIdentityAccess identity, BattleEffectChainAccess effectChain,
        LongSupplier nowMillisSupplier) {
        this(playerLookup, configLookup, identity, effectChain, nowMillisSupplier, null);
    }

    public SightContext(BattlePlayerLookup playerLookup, BattleConfigLookup configLookup,
        BattleIdentityAccess identity, BattleEffectChainAccess effectChain,
        LongSupplier nowMillisSupplier, UnitRegistry unitRegistry) {
        this.playerLookup = playerLookup; // 允许 null，测试场景可传入 null
        this.configLookup = configLookup;
        this.identity = identity;
        this.effectChain = effectChain;
        this.nowMillisSupplier = Objects.requireNonNull(nowMillisSupplier, "nowMillisSupplier");
        this.unitRegistry = unitRegistry;
    }

    public BattleConfigLookup getConfigLookup() {
        return configLookup;
    }

    public BattleIdentityAccess getIdentity() {
        return identity;
    }

    public UnitRegistry getUnitRegistry() {
        return unitRegistry;
    }

    public BattlePlayerLookup getPlayerLookup() {
        return playerLookup;
    }

    public Long resolvePlayerGuidByHeroObjGuid(long heroObjGuid) {
        return playerLookup != null ? playerLookup.resolvePlayerGuidByHeroObjGuid(heroObjGuid) : null;
    }

    public boolean isPlayerObserver(long playerGuid) {
        return playerLookup != null && playerLookup.isPlayerObserver(playerGuid);
    }

    public SightNotifyService getSightNotifyService() {
        if (effectChain == null || effectChain.getSightSystem() == null) {
            return null;
        }
        return effectChain.getSightSystem().getSightNotifyService();
    }

    public long getNowMillis() {
        return Math.max(0L, nowMillisSupplier.getAsLong());
    }
}
