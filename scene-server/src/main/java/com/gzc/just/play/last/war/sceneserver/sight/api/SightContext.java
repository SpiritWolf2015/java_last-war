package com.gzc.just.play.last.war.sceneserver.sight.api;

import java.util.Objects;
import java.util.function.LongSupplier;

import com.gzc.just.play.last.war.sceneserver.battle.world.BattleContextView;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.sight.notify.SightNotifyService;

/**
 * 视野运行时上下文。
 * <p>
 * 目标：为 `ISSightLight` / `ISSightObject` 提供 battle 线程内的统一访问入口，
 * 避免后续把 `BattleContextView`、registry、当前 tick 时间等依赖直接散落到每个实现类字段中。
 */
public final class SightContext {

    private final BattleContextView session;

    private final LongSupplier nowMillisSupplier;

    private final UnitRegistry unitRegistry;

    public SightContext(BattleContextView session, LongSupplier nowMillisSupplier) {
        this(session, nowMillisSupplier, null);
    }

    public SightContext(BattleContextView session, LongSupplier nowMillisSupplier,
        UnitRegistry unitRegistry) {
        this.session = session; // 允许 null，测试场景可传入 null
        this.nowMillisSupplier = Objects.requireNonNull(nowMillisSupplier, "nowMillisSupplier");
        this.unitRegistry = unitRegistry;
    }

    public BattleContextView getSession() {
        return session;
    }

    public UnitRegistry getUnitRegistry() {
        return unitRegistry;
    }

    public BattlePlayerLookup getPlayerLookup() {
        return session;
    }

    public Long resolvePlayerGuidByHeroObjGuid(long heroObjGuid) {
        return session != null ? session.resolvePlayerGuidByHeroObjGuid(heroObjGuid) : null;
    }

    public boolean isPlayerObserver(long playerGuid) {
        return session != null && session.isPlayerObserver(playerGuid);
    }

    public SightNotifyService getSightNotifyService() {
        if (session == null || session.getSightSystem() == null) {
            return null;
        }
        return session.getSightSystem().getSightNotifyService();
    }

    public long getNowMillis() {
        return Math.max(0L, nowMillisSupplier.getAsLong());
    }
}
