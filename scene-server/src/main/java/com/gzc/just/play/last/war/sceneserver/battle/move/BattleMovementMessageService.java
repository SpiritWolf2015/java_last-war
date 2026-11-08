package com.gzc.just.play.last.war.sceneserver.battle.move;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;

/**
 * 移动类入站消息编排服务（service 层）。
 *
 * <p>承接移动方向 / 目标点移动 / 停止移动三个消息的入口层参数校验与委托，
 * 并持有英雄基础移动速度常量。本服务为战斗级组件，由战斗对象图在构造时注入本场依赖，
 * 不持有跨战斗状态，不提供全局反查入口。
 */
@BattleScope
public class BattleMovementMessageService implements InBattleService {

    /**
     * 英雄移动速度：对齐 C++ {@code HeroCfg.xml} 的 {@code n32BaseMoveSpeed = 720}。
     * <p>
     * 单位是“世界单位 / 秒”，与 {@code GameUnit#updateMove} 的
     * {@code moveDistance = speed * deltaTime / 1000.0} 以及 C++
     * {@code SSMoveObject::CalculateStepMoveTarget} 的
     * {@code dir * (GetNowMoveSped()/1000) * timeDiffMs} 完全一致。
     * 客户端 {@code ConvertPosToVector3} 是 {@code pos / 100}，所以 720 约等于 7.2 m/s。
     * <p>
     * 早先写成 6.0（注释“m/s 粗略值”）实际是 6 世界单位/秒 = 0.06 m/s，
     * 英雄看上去就是“原地旋转不动”。
     */
    public static final double DEFAULT_MOVE_SPEED = 720.0;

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
            return BattleMovementAppService.normalizeMoveDir(userId, dirX, dirZ, DEFAULT_MOVE_SPEED);
        }
        return session.getMovementAppService().handlePlayerMove(userId, dirX, dirZ, DEFAULT_MOVE_SPEED);
    }

    /** MoveTar：目标点移动。 */
    public void handleMoveToPosition(Long userId, double x, double z) {
        if (userId == null || userId <= 0) {
            return;
        }
        BattleSession session = resolveBattleSession(userId);
        if (session != null && session.getMovementAppService() != null) {
            session.getMovementAppService().moveTo(userId, x, z, DEFAULT_MOVE_SPEED);
        }
    }

    public void handleStopMove(Long userId) {
        if (userId == null || userId <= 0) {
            return;
        }
        BattleSession session = resolveBattleSession(userId);
        if (session != null && session.getMovementAppService() != null) {
            session.getMovementAppService().stopMove(userId);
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
