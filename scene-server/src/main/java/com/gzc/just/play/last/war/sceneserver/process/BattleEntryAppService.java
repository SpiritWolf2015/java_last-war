package com.gzc.just.play.last.war.sceneserver.process;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleEntryConsts;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleReconnectAssembler;
import com.gzc.just.play.last.war.sceneserver.battle.entry.DisconnectPlayerCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.EnterBattleResult;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoService;
import com.gzc.just.play.last.war.sceneserver.config.BattlePhaseDurationConfig;

/**
 * battle entry 应用服务：承接 EnterBattle / 断线重连编排，并复用 assembler 统一组装回包。
 */
public class BattleEntryAppService implements ProcessService {

    private final BattleInfoService battleInfoService = new BattleInfoService();

    private final BattleUserInfoService battleUserInfoService = new BattleUserInfoService();

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleEntryAppService.class);

    BattleService battleService;

    BattlePhaseDurationConfig battlePhaseDurations;

    EnhancedBattleSessionManager enhancedBattleSessionManager;

    BattleReconnectAssembler battleReconnectAssembler;

    /** 兼容历史测试：单测直接 new 本类后通过反射注入依赖。 */
    public BattleEntryAppService() {
    }

    /** 由显式装配入口构造注入，SHALL NOT 由 Dagger 图构造。 */
    public BattleEntryAppService(
        BattleService battleService,
        BattlePhaseDurationConfig battlePhaseDurations,
        EnhancedBattleSessionManager enhancedBattleSessionManager,
        BattleReconnectAssembler battleReconnectAssembler) {
        this.battleService = battleService;
        this.battlePhaseDurations = battlePhaseDurations;
        this.enhancedBattleSessionManager = enhancedBattleSessionManager;
        this.battleReconnectAssembler = battleReconnectAssembler;
    }

    public EnterBattleResult enterBattle(Long userId,
        Long battleId,
        String nickname,
        Long characterId,
        Long clientTimeMillis) {
        EnterBattleResult result =
            new EnterBattleResult();
        result.setErrorCode(BattleEntryConsts.ERR_OK);

        if (battleId == null || battleId <= 0) {
            result.setErrorCode(BattleEntryConsts.ERR_INVALID_BATTLE);
            return result;
        }

        BattleInfo battle = battleService.getBattleInfo(battleId);
        if (battle == null) {
            battle = battleService.findBattleForEnter(battleId, userId);
        }
        if (battle == null) {
            result.setErrorCode(BattleEntryConsts.ERR_INVALID_BATTLE);
            return result;
        }

        autoAdvanceWaitingBattleIfNeeded(battle);

        BattleUserInfo userInfo = battleService.getPlayerBattleStats(userId);
        if (userInfo == null) {
            boolean joined = battleService.joinBattle(battleId, userId, nickname, characterId);
            if (!joined) {
                result.setErrorCode(BattleEntryConsts.ERR_JOIN_FAILED);
                return result;
            }
            userInfo = battleService.getPlayerBattleStats(userId);
        }

        if (userInfo == null) {
            result.setErrorCode(BattleEntryConsts.ERR_JOIN_FAILED);
            return result;
        }

        if (nickname != null) {
            userInfo.setNickname(nickname);
        }
        if (characterId != null) {
            battleUserInfoService.setCharacterId(userInfo, characterId);
        }

        boolean isReconnect = Boolean.TRUE.equals(battleUserInfoService.getOffline(userInfo));
        userInfo.setOffline(false);
        userInfo.setReconnected(isReconnect);
        userInfo.setOfflineTime(null);
        result.setReconnect(isReconnect);

        long serverTime = System.currentTimeMillis();
        long timeDiff = clientTimeMillis != null ? serverTime - clientTimeMillis : 0L;
        result.setHeroList(battleReconnectAssembler.buildHeroList(battle, timeDiff, userInfo));
        result.setBattleStateChange(battleReconnectAssembler.buildBattleStateChange(battle));

        if (isReconnect) {
            result.setReconnectInfo(battleReconnectAssembler.buildReconnectInfo(battle, userInfo));
            BattleSession session = enhancedBattleSessionManager.getBattleSession(battleId);
            if (session != null) {
                session.getCapabilityBundle().sendReconnectHeroPrivateSnapshots(userId);
            }
        }

        result.setErrorCode(BattleEntryConsts.ERR_OK);
        return result;
    }

    public void handlePlayerDisconnect(Long userId) {
        if (userId == null || userId <= 0) {
            return;
        }

        BattleInfo battle = battleService.getUserBattle(userId);
        if (battle != null && battle.getBattleId() > 0) {
            BattleSession session = enhancedBattleSessionManager.getBattleSession(battle.getBattleId());
            if (session != null) {
                final long uid = userId;
                session.offerCommand(new DisconnectPlayerCommand(battleService, uid));
                return;
            }
        }

        // 无会话即无战斗可写；netinfo 清理由离线消息入口承担，SHALL NOT 在此就地写战斗状态
        LOGGER.warn("Player disconnect without battle session, ignored: userId={}", userId);
    }

    private void autoAdvanceWaitingBattleIfNeeded(BattleInfo battle) {
        if (battle == null || battleInfoService.getStatus(battle) != BattleState.SELECTING_HERO) {
            return;
        }

        long now = System.currentTimeMillis();
        battleInfoService.setStatus(battle, BattleState.SELECTING_HERO);
        battleInfoService.setStateStartTime(battle, now);
        battle.setSelectHeroDeadline(now + battlePhaseDurations.getSelectHeroMillis());
        battle.setSelectRuneDeadline(0L);
        LOGGER.info("Auto-switch battle {} status from SELECTING_HERO on player enter", battle.getBattleId());
    }
}
