package com.gzc.just.play.last.war.sceneserver.battle.move;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.MoveDirCalcService;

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
    private final MoveDirCalcService moveDirCalcService = new MoveDirCalcService();

    /** 本场战斗根对象。 */
    private final BattleSession battleSession;

    /** 玩家战斗状态服务：查询玩家所在战斗。 */
    private final BattleService battleService;

    /**
     * 由 Dagger 战斗对象图构造。
     *
     * @param battleSession 本场战斗根对象
     * @param battleService 玩家战斗状态服务
     */
    @Inject
    public BattleMovementMessageService(BattleSession battleSession, BattleService battleService) {
        this.battleSession = battleSession;
        this.battleService = battleService;
    }

    /**
     * 处理玩家移动方向（GCToSS.AskMoveDir）
     * C++ 对应：CSSBattleMgr::OnMsgFromGC_AskMoveDir -> CSSAI_Hero::AskMoveDir
     */
    public MoveDirResult handlePlayerMove(Long userId, Double dirX, Double dirZ) {
        BattleSession session = resolveBattleSession(userId);
        if (session == null || session.getMovementAppService() == null) {
            return moveDirCalcService.normalizeMoveDir(userId, dirX, dirZ, BattleMoveConsts.DEFAULT_MOVE_SPEED);
        }
        return session.getMovementAppService().handlePlayerMove(session, userId, dirX, dirZ,
            BattleMoveConsts.DEFAULT_MOVE_SPEED);
    }

    /** MoveTar：目标点移动。 */
    public void handleMoveToPosition(Long userId, double x, double z) {
        if (userId == null || userId <= 0) {
            return;
        }
        BattleSession session = resolveBattleSession(userId);
        if (session != null && session.getMovementAppService() != null) {
            session.getMovementAppService().moveTo(session, userId, x, z, BattleMoveConsts.DEFAULT_MOVE_SPEED);
        }
    }

    public void handleStopMove(Long userId) {
        if (userId == null || userId <= 0) {
            return;
        }
        BattleSession session = resolveBattleSession(userId);
        if (session != null && session.getMovementAppService() != null) {
            session.getMovementAppService().stopMove(session, userId);
        }
    }

    /**
     * 定位玩家所在战斗的 BattleSession（per-battle service 的获取入口）。
     *
     * @param userId 玩家 guid
     * @return 玩家所在战斗的会话；玩家不在战斗中时返回 null
     */
    private BattleSession resolveBattleSession(Long userId) {
        if (userId == null || userId <= 0 || battleSession == null) {
            return null;
        }
        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle == null || battle.getBattleId() <= 0) {
            return null;
        }
        return battleSession;
    }
}
