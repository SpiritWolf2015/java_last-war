package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleMoveConsts;
import com.gzc.just.play.last.war.sceneserver.battle.move.MoveDirResult;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryAccess;

/**
 * 移动方向纯计算服务：参数校验与方向归一化，不触碰战斗状态。
 *
 * <p>无状态、无战斗依赖，玩家所在战斗尚未装配时也可用它产出回包，
 * 保持与 battle 内一致的校验口径。
 */
@BattleScope
public class MoveDirCalcService implements InBattleService {

    /** 战斗内值对象构造能力，由编译期图注入。 */
    private final BattleValueFactoryAccess battleValueFactoryAccess;

    @Inject
    public MoveDirCalcService(BattleValueFactoryAccess battleValueFactoryAccess) {
        this.battleValueFactoryAccess = battleValueFactoryAccess;

    }

    /**
     * 参数校验与方向归一化。
     *
     * @param userId       玩家 guid
     * @param dirX         原始方向 X
     * @param dirZ         原始方向 Z
     * @param defaultSpeed 默认移动速度
     * @return 归一化后的移动结果（含错误码）
     */
    public MoveDirResult normalizeMoveDir(Long userId, Double dirX, Double dirZ, double defaultSpeed) {
        MoveDirResult result = battleValueFactoryAccess.moveDirResult();
        battleValueFactoryAccess.setErrorCode(result, BattleMoveConsts.ERR_OK);

        if (userId == null || userId <= 0) {
            battleValueFactoryAccess.setErrorCode(result, BattleMoveConsts.ERR_NOT_IN_BATTLE);
            return result;
        }

        if (dirX == null || dirZ == null
            || (Math.abs(dirX) < BattleMoveConsts.EPS && Math.abs(dirZ) < BattleMoveConsts.EPS)) {
            battleValueFactoryAccess.setErrorCode(result, BattleMoveConsts.ERR_INVALID_DIR);
            return result;
        }

        double len = Math.sqrt(dirX * dirX + dirZ * dirZ);
        battleValueFactoryAccess.setNormalizedDirX(result, dirX / len);
        battleValueFactoryAccess.setNormalizedDirZ(result, dirZ / len);
        battleValueFactoryAccess.setSpeed(result, defaultSpeed);
        return result;
    }
}
