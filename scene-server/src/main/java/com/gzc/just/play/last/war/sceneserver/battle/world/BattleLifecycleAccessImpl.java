package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.List;

import com.gzc.just.play.last.war.sceneserver.battle.finish.BattleFinishRulesService;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleRecoveryAppService;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 单位生命周期能力承载者。
 *
 * <p>早构造、只依赖战斗根对象；运行期把能力方法委托回根对象，供单位对象图按能力域注入。
 */
public class BattleLifecycleAccessImpl implements BattleLifecycleAccess, InBattleService {

    private final BattleRecoveryAppService battleRecoveryAppService;

    private final BattleSession session;

    public BattleLifecycleAccessImpl(BattleSession session) {
        this.session = session;
        this.battleRecoveryAppService = new BattleRecoveryAppService(session);
    }

    @Override
    public boolean rebornHero(long heroObjGuid) {
        return battleRecoveryAppService.autoRebornHero(heroObjGuid);
    }

    @Override
    public BattleFinishRulesService getFinishRules() {
        return session.getFinishRules();
    }

    @Override
    public void requestBattleFinish(int winnerCamp, String reason) {
        session.requestBattleFinish(winnerCamp, reason);
    }

    @Override
    public void addHeroAssist(long heroObjGuid) {
        session.getHeroAssistService().addHeroAssist(heroObjGuid);
    }

    @Override
    public void setBattleRushDelayMillis(long battleRushDelayMillis) {
        session.getReconnectSnapshotService().setBattleRushDelayMillis(battleRushDelayMillis);
    }

    @Override
    public void registerCommonWildMonsterSpawnPoint(int pointId,
        int level,
        List<Integer> npcTypeIds,
        int num,
        boolean random,
        Position bornPos,
        Vector3 bornDir,
        long refreshTimeMillis) {
        session.getCapabilityBundle().registerCommonWildMonsterSpawnPoint(pointId,
            level,
            npcTypeIds,
            num,
            random,
            bornPos,
            bornDir,
            refreshTimeMillis);
    }

    @Override
    public void setCommonWildMonsterLevelDelay(int level, long delayMillis) {
        session.getCapabilityBundle().setCommonWildMonsterLevelDelay(level, delayMillis);
    }

    @Override
    public void beginReliving(GameUnit unit, long reliveEndTimeMillis) {
        session.getPartialGateway().beginReliving(unit, reliveEndTimeMillis);
    }

    @Override
    public void endReliving(GameUnit unit) {
        session.getPartialGateway().endReliving(unit);
    }
}
