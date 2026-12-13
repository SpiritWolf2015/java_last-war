package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.function.LongFunction;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoService;

/** BattleInfoStatsProvider：按 userId 查本场战斗统计。 */
public class BattleInfoStatsProvider implements LongFunction<BattleUserInfo> {

    private final BattleInfoService battleInfoService = new BattleInfoService();

    private final BattleInfo battleInfo;

    public BattleInfoStatsProvider(BattleInfo battleInfo) {
        this.battleInfo = battleInfo;
    }

    @Override
    public BattleUserInfo apply(long uid) {
        return battleInfoService.getUserBattleInfo(battleInfo, uid);
    }
}
