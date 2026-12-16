package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.List;
import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.finish.BattleFinishRulesService;
import com.gzc.just.play.last.war.sceneserver.battle.finish.BattleFinishSink;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleHeroAssistService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleReconnectSnapshotService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleRecoveryAppService;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 单位生命周期能力承载者。
 *
 * <p>早构造、不依赖战斗根对象；装配末尾由 BattleAssembler 一次性 bind 实际承载者，供单位对象图按能力域注入。
 */
@BattleScope
public class BattleLifecycleAccessImpl implements BattleLifecycleAccess, InBattleService {
    @Inject
    public BattleLifecycleAccessImpl() {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleLifecycleAccessImpl.class);

    /** 复活服务。 */
    private BattleRecoveryAppService battleRecoveryAppService;

    /** 战斗命令入口窄接口。 */
    private BattleCommandAccess commandAccess;

    /** 复活状态部分能力窄接口。 */
    private BattleLifecyclePartialAccess partialAccess;

    /** 英雄辅助服务。 */
    private BattleHeroAssistService heroAssistService;

    /** 重连快照服务。 */
    private BattleReconnectSnapshotService reconnectSnapshotService;

    /** 战斗结束规则（运行时由根对象 setter 转发）。 */
    private BattleFinishRulesService finishRules;

    /** 战斗结束出口（运行时由根对象 setter 转发）。 */
    private BattleFinishSink battleFinishSink;

    /** 战斗 ID。 */
    private long battleId;

    /** 由 BattleAssembler 在全部承载者构造完成后一次性注入。 */
    public void bindDependencies(BattleRecoveryAppService battleRecoveryAppService,
        BattleCommandAccess commandAccess, BattleLifecyclePartialAccess partialAccess,
        BattleHeroAssistService heroAssistService,
        BattleReconnectSnapshotService reconnectSnapshotService, long battleId) {
        this.battleRecoveryAppService = battleRecoveryAppService;
        this.commandAccess = commandAccess;
        this.partialAccess = partialAccess;
        this.heroAssistService = heroAssistService;
        this.reconnectSnapshotService = reconnectSnapshotService;
        this.battleId = battleId;
    }

    /** 覆盖复活状态部分能力承载者；供后置装配与能力录制注入共用。 */
    public void bindPartialAccess(BattleLifecyclePartialAccess partialAccess) {
        this.partialAccess = partialAccess;
    }

    /** 覆盖战斗结束规则；由根对象 setFinishRules 转发。 */
    public void bindFinishRules(BattleFinishRulesService finishRules) {
        this.finishRules = finishRules;
    }

    /** 覆盖战斗结束出口；由根对象 setBattleFinishSink 转发。 */
    public void bindBattleFinishSink(BattleFinishSink battleFinishSink) {
        this.battleFinishSink = battleFinishSink;
    }

    @Override
    public boolean rebornHero(long heroObjGuid) {
        return battleRecoveryAppService.autoRebornHero(heroObjGuid);
    }

    @Override
    public BattleFinishRulesService getFinishRules() {
        return finishRules;
    }

    @Override
    public void requestBattleFinish(int winnerCamp, String reason) {
        if (battleFinishSink != null) {
            battleFinishSink.requestFinish(battleId, winnerCamp, reason);
        } else {
            LOGGER.warn("[BATTLE_FINISH] finish sink not registered: battleId={}, winnerCamp={}, reason={}",
                battleId, winnerCamp, reason);
        }
    }

    @Override
    public void addHeroAssist(long heroObjGuid) {
        heroAssistService.addHeroAssist(heroObjGuid);
    }

    @Override
    public void setBattleRushDelayMillis(long battleRushDelayMillis) {
        reconnectSnapshotService.setBattleRushDelayMillis(battleRushDelayMillis);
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
        commandAccess.registerCommonWildMonsterSpawnPoint(pointId,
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
        commandAccess.setCommonWildMonsterLevelDelay(level, delayMillis);
    }

    @Override
    public void beginReliving(GameUnit unit, long reliveEndTimeMillis) {
        partialAccess.beginReliving(unit, reliveEndTimeMillis);
    }

    @Override
    public void endReliving(GameUnit unit) {
        partialAccess.endReliving(unit);
    }
}
