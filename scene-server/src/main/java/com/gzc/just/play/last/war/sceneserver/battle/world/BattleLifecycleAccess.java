package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.List;

import com.gzc.just.play.last.war.sceneserver.battle.finish.BattleFinishRulesService;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;

/**
 * 生命周期与结束能力：复活、助攻、结束判定、野怪刷新运行态与参数写入。
 */
public interface BattleLifecycleAccess {

    boolean rebornHero(long heroObjGuid);

    BattleFinishRulesService getFinishRules();

    void requestBattleFinish(int winnerCamp, String reason);

    void addHeroAssist(long heroObjGuid);

    void setBattleRushDelayMillis(long battleRushDelayMillis);

    void registerCommonWildMonsterSpawnPoint(int pointId, int level, List<Integer> npcTypeIds,
        int num, boolean random, Position bornPos, Vector3 bornDir, long refreshTimeMillis);

    void setCommonWildMonsterLevelDelay(int level, long delayMillis);
}
