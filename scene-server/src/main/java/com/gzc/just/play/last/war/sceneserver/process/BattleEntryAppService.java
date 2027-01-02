package com.gzc.just.play.last.war.sceneserver.process;

import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleEntryConsts;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleReconnectAssembler;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.EnterBattleResult;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoAccess;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCommandAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleValueFactoryAccess;
import com.gzc.just.play.last.war.sceneserver.config.BattlePhaseDurationConfig;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessBattleInfoQueryDao;

/**
 * battle entry 应用服务：承接 EnterBattle / 断线重连编排，并复用 assembler 统一组装回包。
 */
public final class BattleEntryAppService implements ProcessService {

    /** 战斗内值对象构造能力，由编译期图注入。 */
    private final BattleValueFactoryAccess battleValueFactoryAccess;

    /** 战斗中用户信息别名与兜底写入能力，由编译期图注入。 */
    private final BattleUserInfoAccess battleUserInfoAccess;

    /** 战斗信息状态与派生计算能力，由编译期图注入。 */
    private final BattleInfoAccess battleInfoAccess;

    private final ProcessBattleInfoQueryDao processBattleInfoQueryDao;

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleEntryAppService.class);

    BattleService battleService;

    BattlePhaseDurationConfig battlePhaseDurations;

    EnhancedBattleSessionManager enhancedBattleSessionManager;

    BattleReconnectAssembler battleReconnectAssembler;

    /** 兼容历史测试：单测直接 new 本类后通过反射注入依赖。 */
    public BattleEntryAppService() {
        this.battleValueFactoryAccess = null;

        this.battleInfoAccess = null;
        this.battleUserInfoAccess = null;
        this.processBattleInfoQueryDao = null;
    }

    /** 由编译期子图经 {@code @BindsInstance} 绑定的运行期依赖构造注入。 */
    @Inject
    public BattleEntryAppService(BattleService battleService,
        BattlePhaseDurationConfig battlePhaseDurations,
        EnhancedBattleSessionManager enhancedBattleSessionManager,
        BattleReconnectAssembler battleReconnectAssembler,
        ProcessBattleInfoQueryDao processBattleInfoQueryDao, BattleInfoAccess battleInfoAccess,
        BattleUserInfoAccess battleUserInfoAccess, BattleValueFactoryAccess battleValueFactoryAccess) {
        this.battleValueFactoryAccess = battleValueFactoryAccess;

        this.battleUserInfoAccess = battleUserInfoAccess;

        this.battleInfoAccess = battleInfoAccess;

        this.battleService = battleService;
        this.battlePhaseDurations = battlePhaseDurations;
        this.enhancedBattleSessionManager = enhancedBattleSessionManager;
        this.battleReconnectAssembler = battleReconnectAssembler;
        this.processBattleInfoQueryDao = processBattleInfoQueryDao;
    }

    public EnterBattleResult enterBattle(Long userId,
        Long battleId,
        String nickname,
        Long characterId,
        Long clientTimeMillis,
        BattleCommandAccess commandAccess) {
        EnterBattleResult result =
            battleValueFactoryAccess.enterBattleResult();
        battleValueFactoryAccess.setErrorCode(result, BattleEntryConsts.ERR_OK);

        if (battleId == null || battleId <= 0) {
            battleValueFactoryAccess.setErrorCode(result, BattleEntryConsts.ERR_INVALID_BATTLE);
            return result;
        }

        BattleInfo battle = battleService.getBattleInfo(battleId);
        if (battle == null) {
            battle = battleService.findBattleForEnter(battleId, userId);
        }
        if (battle == null) {
            battleValueFactoryAccess.setErrorCode(result, BattleEntryConsts.ERR_INVALID_BATTLE);
            return result;
        }

        autoAdvanceWaitingBattleIfNeeded(battle);

        BattleUserInfo userInfo = battleService.getPlayerBattleStats(userId);
        if (userInfo == null) {
            boolean joined = battleService.joinBattle(battleId, userId, nickname, characterId);
            if (!joined) {
                battleValueFactoryAccess.setErrorCode(result, BattleEntryConsts.ERR_JOIN_FAILED);
                return result;
            }
            userInfo = battleService.getPlayerBattleStats(userId);
        }

        if (userInfo == null) {
            battleValueFactoryAccess.setErrorCode(result, BattleEntryConsts.ERR_JOIN_FAILED);
            return result;
        }

        if (nickname != null) {
            battleUserInfoAccess.setNickname(userInfo, nickname);
        }
        if (characterId != null) {
            battleUserInfoAccess.setCharacterId(userInfo, characterId);
        }

        boolean isReconnect = Boolean.TRUE.equals(battleUserInfoAccess.getOffline(userInfo));
        battleUserInfoAccess.setOffline(userInfo, false);
        battleUserInfoAccess.setReconnected(userInfo, isReconnect);
        battleUserInfoAccess.setOfflineTime(userInfo, null);
        battleValueFactoryAccess.setReconnect(result, isReconnect);

        long serverTime = System.currentTimeMillis();
        long timeDiff = clientTimeMillis != null ? serverTime - clientTimeMillis : 0L;
        battleValueFactoryAccess.setHeroList(result,
            battleReconnectAssembler.buildHeroList(battle, timeDiff, userInfo));
        battleValueFactoryAccess.setBattleStateChange(result, battleReconnectAssembler.buildBattleStateChange(battle));

        if (isReconnect) {
            battleValueFactoryAccess.setReconnectInfo(result,
                battleReconnectAssembler.buildReconnectInfo(battle, userInfo));
            if (commandAccess != null) {
                commandAccess.sendReconnectHeroPrivateSnapshots(userId);
            }
        }

        battleValueFactoryAccess.setErrorCode(result, BattleEntryConsts.ERR_OK);
        return result;
    }

    private void autoAdvanceWaitingBattleIfNeeded(BattleInfo battle) {
        if (battle == null || battleInfoAccess.getStatus(battle) != BattleState.SELECTING_HERO) {
            return;
        }

        long now = System.currentTimeMillis();
        battleInfoAccess.setStatus(battle, BattleState.SELECTING_HERO);
        battleInfoAccess.setStateStartTime(battle, now);
        processBattleInfoQueryDao.updateSelectHeroDeadline(battle, now + battlePhaseDurations.getSelectHeroMillis());
        processBattleInfoQueryDao.updateSelectRuneDeadline(battle, 0L);
        LOGGER.info("Auto-switch battle {} status from SELECTING_HERO on player enter",
            processBattleInfoQueryDao.queryBattleId(battle));
    }
}
