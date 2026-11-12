package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.Objects;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;

/**
 * 战斗心跳阶段推进系统：由 owner 线程按 100ms 节拍驱动，承接阶段判定与超时检查。
 *
 * <p>对齐 C++ CSSBattleMgr::OnBattleHeartBeat 在 actor 线程内的 100ms 定时器；
 * 阶段推进逻辑逐句保留在 {@link BattleService#advanceBattlePhase}，本类只做单行委托，
 * SHALL NOT 直接读写战斗状态，SHALL NOT 由进程级调度线程遍历所有战斗。
 */
public class BattleHeartbeatTickSystem implements InBattleService {

    private final BattleService battleService;

    private final BattleInfo battleInfo;

    /**
     * @param battleService 战斗业务编排服务
     * @param battleInfo    本场战斗信息
     */
    public BattleHeartbeatTickSystem(BattleService battleService, BattleInfo battleInfo) {
        this.battleService = Objects.requireNonNull(battleService, "battleService");
        this.battleInfo = Objects.requireNonNull(battleInfo, "battleInfo");
    }

    /**
     * 推进本场战斗的阶段状态。
     *
     * @param nowMillis 当前时间戳（毫秒）
     */
    public void tick(long nowMillis) {
        battleService.advanceBattlePhase(battleInfo, nowMillis);
    }
}
