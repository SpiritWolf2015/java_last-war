package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.function.LongFunction;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoAccess;

/** BattleInfoStatsProvider：按 userId 查本场战斗统计。 */
public class BattleInfoStatsProvider implements LongFunction<BattleUserInfo> {

    /** 战斗信息状态与派生计算能力，由编译期图注入。 */
    private final BattleInfoAccess battleInfoAccess;

        private final BattleInfo battleInfo;

    public BattleInfoStatsProvider(BattleInfo battleInfo, BattleInfoAccess battleInfoAccess) {
        this.battleInfoAccess = battleInfoAccess;

        this.battleInfo = battleInfo;
    }

    @Override
    public BattleUserInfo apply(long uid) {
        return battleInfoAccess.getUserBattleInfo(battleInfo, uid);
    }
}
