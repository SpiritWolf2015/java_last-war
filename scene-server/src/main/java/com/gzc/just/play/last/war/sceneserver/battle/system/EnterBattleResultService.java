package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleModelConsts;
import com.gzc.just.play.last.war.sceneserver.battle.model.EnterBattleResult;

/**
 * 进入战斗结果的成功判定服务。
 *
 * <p>{@link EnterBattleResult} 是纯数据载体，其成功判定按贫血化判据落在服务层。
 */
@BattleScope
public class EnterBattleResultService implements InBattleService {
    @Inject
    public EnterBattleResultService() {
    }

    /**
     * 判断进入战斗是否成功（错误码为 0）。
     *
     * @param result 进入战斗结果
     * @return 成功返回 true
     */
    public boolean isSuccess(EnterBattleResult result) {
        return result.getErrorCode() == BattleModelConsts.ERR_OK;
    }
}
