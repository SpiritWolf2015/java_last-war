package com.gzc.just.play.last.war.sceneserver.battle.phase;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleCommandExecutor;

/**
 * battle phase 应用服务：统一承接选英雄、符文页、加载完成等战前 phase 入口桥接。
 */
public class BattlePhaseAppService implements InBattleService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BattlePhaseAppService.class);

    @Autowired
    private BattleService battleService;

    @Autowired
    private BattleCommandExecutor battleCommandExecutor;

    public void selectCharacter(Long userId, Long characterId, Integer heroTypeId) {
        if (userId == null || userId <= 0) {
            return;
        }

        final long uid = userId;
        final Long cid = characterId;
        final Integer hid = heroTypeId;
        battleCommandExecutor.executeInBattle(uid, session -> {
            try {
                BattleUserInfo userInfo = battleService.getPlayerBattleStats(uid);
                if (userInfo != null) {
                    BattleUserInfoService.setCharacterId(userInfo, cid);
                    userInfo.setCharacterTypeId(hid);
                    userInfo.setHeroChoosed(true);
                }
            } catch (Exception e) {
                LOGGER.error("Exception in select-role", e);
            }
        });
    }

    public void trySelectHero(Long userId, Integer heroId) {
        if (userId == null || userId <= 0) {
            return;
        }

        final long uid = userId;
        final int hid = heroId != null ? heroId : 0;
        battleCommandExecutor.executeInBattle(uid, session -> {
            try {
                boolean success = battleService.trySelectHero(uid, hid);
                if (!success) {
                    LOGGER.warn(
                        "handleTrySelectHero: battleService.trySelectHero returned false for userId={} heroId={}", uid,
                        hid);
                }
            } catch (Exception e) {
                LOGGER.error("Exception in try-select-hero", e);
            }
        });
    }

    public void selectHero(Long userId, Integer heroId) {
        if (userId == null || userId <= 0) {
            return;
        }

        final long uid = userId;
        final int hid = heroId != null ? heroId : 0;
        battleCommandExecutor.executeInBattle(uid, session -> {
            try {
                boolean success = battleService.selectHero(uid, hid);
                if (!success && LOGGER.isDebugEnabled()) {
                    LOGGER.debug("handleSelectHero rejected: userId={} heroId={}", uid, hid);
                }
            } catch (Exception e) {
                LOGGER.error("Exception in lock-hero", e);
            }
        });
    }

    public void selectRunePage(Long userId, Integer runePageIndex) {
        if (userId == null || userId <= 0) {
            return;
        }

        final long uid = userId;
        final int page = runePageIndex != null ? runePageIndex : 0;
        battleCommandExecutor.executeInBattle(uid, session -> {
            try {
                battleService.selectRunePage(uid, page);
            } catch (Exception e) {
                LOGGER.error("Exception in select-rune-page", e);
            }
        });
    }

    public void loadBattleComplete(Long userId) {
        if (userId == null || userId <= 0) {
            return;
        }

        final long uid = userId;
        battleCommandExecutor.executeInBattle(uid, session -> {
            try {
                BattleUserInfo userInfo = battleService.getPlayerBattleStats(uid);
                boolean shouldReplayReconnectWorld = userInfo != null && BattleUserInfoService.getReconnected(userInfo);

                battleService.markPlayerLoadComplete(uid);

                BattleInfo currentBattle = battleService.getUserBattle(uid);
                boolean battleAlreadyPlaying = session.getBattleState() == BattleState.IN_PROGRESS
                    || (currentBattle != null && BattleInfoService.getStatus(currentBattle) == BattleState.IN_PROGRESS);
                if (shouldReplayReconnectWorld && battleAlreadyPlaying) {
                    session.sendReconnectWorldSnapshots(uid);
                    if (userInfo != null) {
                        userInfo.setReconnected(false);
                    }
                }
            } catch (Exception e) {
                LOGGER.error("Exception in load-complete", e);
            }
        });
    }
}
