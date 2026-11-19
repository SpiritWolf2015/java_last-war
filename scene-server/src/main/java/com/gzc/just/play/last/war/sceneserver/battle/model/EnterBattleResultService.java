package com.gzc.just.play.last.war.sceneserver.battle.model;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;

/**
 * 进入战斗结果的成功判定服务。
 *
 * <p>{@link EnterBattleResult} 是纯数据载体，其成功判定按贫血化判据落在服务层。
 */
public final class EnterBattleResultService implements InBattleService {

    private static final int ERR_OK = 0;

    private EnterBattleResultService() {
    }

    /**
     * 判断进入战斗是否成功（错误码为 0）。
     *
     * @param result 进入战斗结果
     * @return 成功返回 true
     */
    public static boolean isSuccess(EnterBattleResult result) {
        return result.getErrorCode() == ERR_OK;
    }
}
