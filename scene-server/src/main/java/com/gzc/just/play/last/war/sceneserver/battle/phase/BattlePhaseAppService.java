package com.gzc.just.play.last.war.sceneserver.battle.phase;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleCommandExecutor;

/**
 * battle phase 应用服务：统一承接选英雄、符文页、加载完成等战前 phase 入口桥接。
 */
@Service
public class BattlePhaseAppService {

    private static final Logger log = LoggerFactory.getLogger(BattlePhaseAppService.class);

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
                    userInfo.setCharacterId(cid);
                    userInfo.setCharacterTypeId(hid);
                    userInfo.setHeroChoosed(true);
                }
            } catch (Exception e) {
                log.error("Exception in select-role", e);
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
                    log.warn("handleTrySelectHero: battleService.trySelectHero returned false for userId={} heroId={}", uid, hid);
                }
            } catch (Exception e) {
                log.error("Exception in try-select-hero", e);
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
                if (!success && log.isDebugEnabled()) {
                    log.debug("handleSelectHero rejected: userId={} heroId={}", uid, hid);
                }
            } catch (Exception e) {
                log.error("Exception in lock-hero", e);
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
                log.error("Exception in select-rune-page", e);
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
                boolean shouldReplayReconnectWorld = userInfo != null && userInfo.getReconnected();

                battleService.markPlayerLoadComplete(uid);

                BattleInfo currentBattle = battleService.getUserBattle(uid);
                boolean battleAlreadyPlaying = session.getBattleState() == BattleState.IN_PROGRESS
                        || (currentBattle != null && currentBattle.getStatus() == BattleState.IN_PROGRESS);
                if (shouldReplayReconnectWorld && battleAlreadyPlaying) {
                    session.sendReconnectWorldSnapshots(uid);
                    if (userInfo != null) {
                        userInfo.setReconnected(false);
                    }
                }
            } catch (Exception e) {
                log.error("Exception in load-complete", e);
            }
        });
    }
}
