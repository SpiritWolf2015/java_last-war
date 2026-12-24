package com.gzc.just.play.last.war.sceneserver.battle.move;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleMovementAppService;
import com.gzc.just.play.last.war.sceneserver.battle.system.MoveDirCalcService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;

/**
 * 移动类入站消息编排服务（service 层）。
 *
 * <p>承接移动方向 / 目标点移动 / 停止移动三个消息的入口层参数校验与委托，
 * 并持有英雄基础移动速度常量。本服务为战斗级组件，由战斗对象图在构造时注入本场依赖，
 * 不持有跨战斗状态，不提供全局反查入口。
 */
@BattleScope
public class BattleMovementMessageService implements InBattleService {

    /** 无状态方向计算服务，构造期创建，SHALL NOT 用静态工具调用。 */
    private final MoveDirCalcService moveDirCalcService;

    /** 本场移动编排服务：图装配期注入，同线程直接调用业务方法。 */
    private final BattleMovementAppService movementAppService;

    /** 本场战斗能力域集合：提供本场 BattleInfo 只读视图。 */
    private final BattleCapabilityBundle capabilityBundle;

    /**
     * 由 Dagger 战斗对象图构造。
     *
     * @param movementAppService 本场移动编排服务
     * @param capabilityBundle 本场战斗能力域集合
     * @param moveDirCalcService 无状态方向计算服务
     */
    @Inject
    public BattleMovementMessageService(BattleMovementAppService movementAppService,
        BattleCapabilityBundle capabilityBundle,
        MoveDirCalcService moveDirCalcService) {
        this.moveDirCalcService = moveDirCalcService;
        this.movementAppService = movementAppService;
        this.capabilityBundle = capabilityBundle;
    }

    /**
     * 处理玩家移动方向（GCToSS.AskMoveDir）
     * C++ 对应：CSSBattleMgr::OnMsgFromGC_AskMoveDir -> CSSAI_Hero::AskMoveDir
     */
    public MoveDirResult handlePlayerMove(Long userId, Double dirX, Double dirZ) {
        if (!isUserInBattle(userId)) {
            return moveDirCalcService.normalizeMoveDir(userId, dirX, dirZ, BattleMoveConsts.DEFAULT_MOVE_SPEED);
        }
        return movementAppService.handlePlayerMove(userId, dirX, dirZ, BattleMoveConsts.DEFAULT_MOVE_SPEED);
    }

    /** MoveTar：目标点移动。 */
    public void handleMoveToPosition(Long userId, double x, double z) {
        if (userId == null || userId <= 0) {
            return;
        }
        if (isUserInBattle(userId)) {
            movementAppService.moveTo(userId, x, z, BattleMoveConsts.DEFAULT_MOVE_SPEED);
        }
    }

    public void handleStopMove(Long userId) {
        if (userId == null || userId <= 0) {
            return;
        }
        if (isUserInBattle(userId)) {
            movementAppService.stopMove(userId);
        }
    }

    /**
     * 判定玩家是否处于有效战斗中；移动编排服务由图注入，不再需要反查战斗根对象。
     *
     * @param userId 玩家 guid
     * @return 玩家处于有效战斗中时返回 true
     */
    private boolean isUserInBattle(Long userId) {
        if (userId == null || userId <= 0) {
            return false;
        }
        BattleInfo battle = capabilityBundle.getBattleInfo();
        return battle != null && battle.getBattleId() > 0;
    }
}
