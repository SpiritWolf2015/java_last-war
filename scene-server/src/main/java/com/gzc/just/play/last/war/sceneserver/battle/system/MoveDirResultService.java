package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleMoveConsts;
import com.gzc.just.play.last.war.sceneserver.battle.move.MoveDirResult;

/**
 * 方向移动结果的成功判定服务。
 *
 * <p>{@link MoveDirResult} 是纯数据载体，其成功判定按贫血化判据落在服务层。
 */
@BattleScope
public class MoveDirResultService implements InBattleService {
    @Inject
    public MoveDirResultService() {
    }

    /**
     * 判断移动方向归一化是否成功（错误码为 0）。
     *
     * @param result 方向移动结果
     * @return 成功返回 true
     */
    public boolean isSuccess(MoveDirResult result) {
        return result.getErrorCode() == BattleMoveConsts.ERR_OK;
    }
}
