package com.gzc.just.play.last.war.sceneserver.battle.entry;

import java.util.List;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;

/** 英雄兵种分配能力，供战斗服务按窄接口依赖。 */
public interface BattleHeroTypeAssignAccess {

    /** 按战斗随机种子与用户信息分配英雄兵种，可带地图 ID 覆盖。 */
    int[] assign(long seed, List<BattleUserInfo> users, Integer mapId);
}
