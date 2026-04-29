package com.gzc.just.play.last.war.sceneserver.sight.api;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.world.PlayerRegistry;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.sight.notify.SightNotifyService;

import java.util.Objects;
import java.util.function.LongSupplier;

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
        this.session = Objects.requireNonNull(session, "session");
        this.nowMillisSupplier = Objects.requireNonNull(nowMillisSupplier, "nowMillisSupplier");
    }

    public BattleSession getSession() {
        return session;
    }

    public UnitRegistry getUnitRegistry() {
        return session.getUnitRegistry();
    }

    public PlayerRegistry getPlayerRegistry() {
        return session.getPlayerRegistry();
    }

    public Long resolvePlayerGuidByHeroObjGuid(long heroObjGuid) {
        return session.resolvePlayerGuidByHeroObjGuid(heroObjGuid);
    }

    public boolean isPlayerObserver(long playerGuid) {
        return session.isPlayerObserver(playerGuid);
    }

    public SightNotifyService getSightNotifyService() {
        return session.getSightSystem().getSightNotifyService();
    }

    public long getNowMillis() {
        return Math.max(0L, nowMillisSupplier.getAsLong());
    }
}
