package com.gzc.just.play.last.war.sceneserver.battle.entry;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.model.EnterBattleResult;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.config.BattlePhaseDurationConfig;

/**
 * battle entry 应用服务：承接 EnterBattle / 断线重连编排，并复用 assembler 统一组装回包。
 */
public class BattleEntryAppService implements InBattleService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BattleEntryAppService.class);

    private static final int ERR_OK = 0;

    private static final int ERR_INVALID_BATTLE = 2;

    private static final int ERR_JOIN_FAILED = 3;

    @Autowired
    private BattleService battleService;

    @Autowired
    private BattlePhaseDurationConfig battlePhaseDurations;

    @Autowired
    private EnhancedBattleSessionManager enhancedBattleSessionManager;

    @Autowired
    private BattleReconnectAssembler battleReconnectAssembler;

    public EnterBattleResult enterBattle(Long userId,
        Long battleId,
        String nickname,
        Long characterId,
        Long clientTimeMillis) {
        EnterBattleResult result =
            new EnterBattleResult();
        result.setErrorCode(ERR_OK);

        if (battleId == null || battleId <= 0) {
            result.setErrorCode(ERR_INVALID_BATTLE);
            return result;
        }

        BattleInfo battle = battleService.getBattleInfo(battleId);
        if (battle == null) {
            battle = battleService.findBattleForEnter(battleId, userId);
        }
        if (battle == null) {
            result.setErrorCode(ERR_INVALID_BATTLE);
            return result;
        }

        autoAdvanceWaitingBattleIfNeeded(battle);

        BattleUserInfo userInfo = battleService.getPlayerBattleStats(userId);
        if (userInfo == null) {
            boolean joined = battleService.joinBattle(battleId, userId, nickname, characterId);
            if (!joined) {
                result.setErrorCode(ERR_JOIN_FAILED);
                return result;
            }
            userInfo = battleService.getPlayerBattleStats(userId);
        }

        if (userInfo == null) {
            result.setErrorCode(ERR_JOIN_FAILED);
            return result;
        }

        if (nickname != null) {
            userInfo.setNickname(nickname);
        }
        if (characterId != null) {
            BattleUserInfoService.setCharacterId(userInfo, characterId);
        }

        boolean isReconnect = Boolean.TRUE.equals(BattleUserInfoService.getOffline(userInfo));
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
                session.sendReconnectHeroPrivateSnapshots(userId);
            }
        }

        result.setErrorCode(ERR_OK);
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
                session.submitCommand(s -> battleService.handlePlayerDisconnection(uid));
                return;
            }
        }

        // 无会话即无战斗可写；netinfo 清理由离线消息入口承担，SHALL NOT 在此就地写战斗状态
        LOGGER.warn("Player disconnect without battle session, ignored: userId={}", userId);
    }

    private void autoAdvanceWaitingBattleIfNeeded(BattleInfo battle) {
        if (battle == null || BattleInfoService.getStatus(battle) != BattleState.SELECTING_HERO) {
            return;
        }

        long now = System.currentTimeMillis();
        BattleInfoService.setStatus(battle, BattleState.SELECTING_HERO);
        BattleInfoService.setStateStartTime(battle, now);
        battle.setSelectHeroDeadline(now + battlePhaseDurations.getSelectHeroMillis());
        battle.setSelectRuneDeadline(0L);
        LOGGER.info("Auto-switch battle {} status from SELECTING_HERO on player enter", battle.getBattleId());
    }
}
