package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.Objects;
import java.util.function.LongConsumer;
import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleEffectTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattlePassiveTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleReconnectSnapshotService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleRobotAiTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSightTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSpawnSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitTickSystem;

/**
 * tick 分发对象：持有各 phase 系统，统一收口 battle 主循环的阶段调用。
 *
 * <p>{@link BattleActorRuntime} 以本对象作为 tick 入口驱动主循环；
 * 本对象收口全部 phase 系统与一帧内的固定推进顺序，
 * 由 {@link BattleLifecycleCoordinator} 在一次调用中驱动。
 */
@BattleScope
public final class BattleTickDispatcher implements InBattleService, LongConsumer {

    private final BattleRobotAiTickSystem robotAiTickSystem;

    private final BattleUnitTickSystem unitTickSystem;

    private final BattleEffectTickSystem effectTickSystem;

    private final BattlePassiveTickSystem passiveTickSystem;

    private final BattleSpawnSystem spawnSystem;

    private final BattleSightTickSystem sightTickSystem;

    private final BattleReconnectSnapshotService rushTimingService;

    private LongConsumer actorTickDelegate = new NoopLongConsumer();

    private LongConsumer heartbeatDelegate = new NoopLongConsumer();

    @Inject
    public BattleTickDispatcher(BattleRobotAiTickSystem robotAiTickSystem,
        BattleUnitTickSystem unitTickSystem,
        BattleEffectTickSystem effectTickSystem,
        BattlePassiveTickSystem passiveTickSystem,
        BattleSpawnSystem spawnSystem,
        BattleSightTickSystem sightTickSystem,
        BattleReconnectSnapshotService rushTimingService) {
        this.robotAiTickSystem = Objects.requireNonNull(robotAiTickSystem, "robotAiTickSystem");
        this.unitTickSystem = Objects.requireNonNull(unitTickSystem, "unitTickSystem");
        this.effectTickSystem = Objects.requireNonNull(effectTickSystem, "effectTickSystem");
        this.passiveTickSystem = Objects.requireNonNull(passiveTickSystem, "passiveTickSystem");
        this.spawnSystem = Objects.requireNonNull(spawnSystem, "spawnSystem");
        this.sightTickSystem = Objects.requireNonNull(sightTickSystem, "sightTickSystem");
        this.rushTimingService = Objects.requireNonNull(rushTimingService, "rushTimingService");
    }

    /**
     * 绑定 actor 主循环的 tick 编排入口（由 BattleSession 在装配期设置）。
     *
     * @param actorTickDelegate 主循环 tick 编排入口
     */
    public void bindActorTickDelegate(LongConsumer actorTickDelegate) {
        this.actorTickDelegate = Objects.requireNonNull(actorTickDelegate, "actorTickDelegate");
    }

    /**
     * 绑定 owner 线程 100ms 心跳节拍的委托（由 BattleAssembler 在装配期设置）。
     *
     * @param heartbeatDelegate 心跳阶段推进入口
     */
    public void bindHeartbeatDelegate(LongConsumer heartbeatDelegate) {
        this.heartbeatDelegate = Objects.requireNonNull(heartbeatDelegate, "heartbeatDelegate");
    }

    @Override
    public void accept(long nowMillis) {
        actorTickDelegate.accept(nowMillis);
    }

    /** 由 BattleActorRuntime 按 100ms 节拍调用，在 owner 线程内推进本场战斗阶段。 */
    public void dispatchHeartbeatTick(long nowMillis) {
        heartbeatDelegate.accept(nowMillis);
    }

    /** 按主循环固定顺序推进本帧全部 phase，顺序 SHALL 与生命周期编排器逐字一致。 */
    public void dispatchAllPhaseTicks(long nowMillis, long deltaMillis) {
        dispatchRobotAiTick(nowMillis);
        dispatchUnitTick(nowMillis, deltaMillis);
        dispatchEffectTick(nowMillis, (int) deltaMillis);
        dispatchPassiveTick(nowMillis, (int) deltaMillis);
        dispatchSpawnTick(nowMillis);
        dispatchRushTimingTick(nowMillis);
        dispatchSightTick(nowMillis);
    }

    public void dispatchRobotAiTick(long nowMillis) {
        robotAiTickSystem.tick(nowMillis);
    }

    public void dispatchUnitTick(long nowMillis, long deltaMillis) {
        unitTickSystem.tick(nowMillis, deltaMillis);
    }

    public void dispatchEffectTick(long nowMillis, int deltaMillis) {
        effectTickSystem.tick(nowMillis, deltaMillis);
    }

    public void dispatchPassiveTick(long nowMillis, int deltaMillis) {
        passiveTickSystem.tick(nowMillis, deltaMillis);
    }

    public void dispatchSpawnTick(long nowMillis) {
        spawnSystem.tick(nowMillis);
    }

    public void dispatchSightTick(long nowMillis) {
        sightTickSystem.tick(nowMillis);
    }

    /** 推进 rush timing 状态机并在解锁瞬间广播游戏计时起点（对齐 C++ SyncBattleSpanTime）。 */
    public void dispatchRushTimingTick(long nowMillis) {
        rushTimingService.tickBattleRushTiming(nowMillis);
    }
}
