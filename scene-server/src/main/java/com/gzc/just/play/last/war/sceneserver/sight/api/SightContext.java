package com.gzc.just.play.last.war.sceneserver.sight.api;

import java.util.Objects;
import java.util.function.LongSupplier;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.world.PlayerRegistry;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.sight.notify.SightNotifyService;

/**
 * 视野运行时上下文。
 * <p>
 * 目标：为 `ISSightLight` / `ISSightObject` 提供 battle 线程内的统一访问入口，
 * 避免后续把 `BattleSession`、registry、当前 tick 时间等依赖直接散落到每个实现类字段中。
 */
public final class SightContext {

    private final BattleSession session;

    private final LongSupplier nowMillisSupplier;

    public SightContext(BattleSession session, LongSupplier nowMillisSupplier) {
        this.session = session; // 允许 null，测试场景可传入 null
        this.nowMillisSupplier = Objects.requireNonNull(nowMillisSupplier, "nowMillisSupplier");
    }

    public BattleSession getSession() {
        return session;
    }

    public UnitRegistry getUnitRegistry() {
        return session != null ? session.getUnitRegistry() : null;
    }

    public PlayerRegistry getPlayerRegistry() {
        return session != null ? session.getPlayerRegistry() : null;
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
