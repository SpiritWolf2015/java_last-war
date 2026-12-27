package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePhaseContextAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleSeedDao;
import com.gzc.just.play.last.war.sceneserver.process.BattlePhaseTickSink;

/**
 * 战斗心跳阶段推进系统：由 owner 线程按 100ms 节拍驱动，承接阶段判定与超时检查。
 *
 * <p>对齐 C++ CSSBattleMgr::OnBattleHeartBeat 在 actor 线程内的 100ms 定时器；
 * 阶段推进逻辑逐句保留在 {@link BattlePhaseTickSink#advanceBattlePhase}，本类只做单行委托，
 * SHALL NOT 直接读写战斗状态，SHALL NOT 由进程级调度线程遍历所有战斗。
 *
 * <p>由 {@code @BattleScope} 编译期图构造：本场入参经 {@link BattleSeed} 绑定，
 * 阶段推进服务经 {@link BattlePhaseTickSink} 窄接口注入，SHALL NOT 由工厂手写 new。
 */
@BattleScope
public class BattleHeartbeatTickSystem implements InBattleService {

    private final BattlePhaseTickSink sink;

    private final BattleSeedDao seedDao;

    private final BattlePhaseContextAccess context;

    /**
     * 由 Dagger 战斗对象图构造。
     *
     * @param sink 阶段推进入口窄接口
     * @param seedDao 本场战斗创建入参 dao 承载者
     * @param context 本场战斗阶段上下文
     */
    @Inject
    public BattleHeartbeatTickSystem(BattlePhaseTickSink sink, BattleSeedDao seedDao,
        BattlePhaseContextAccess context) {
        this.sink = sink;
        this.seedDao = seedDao;
        this.context = context;
    }

    /**
     * 推进本场战斗的阶段状态。
     *
     * @param nowMillis 当前时间戳（毫秒）
     */
    public void tick(long nowMillis) {
        sink.advanceBattlePhase(seedDao.queryBattleInfo(), nowMillis, context);
    }
}
