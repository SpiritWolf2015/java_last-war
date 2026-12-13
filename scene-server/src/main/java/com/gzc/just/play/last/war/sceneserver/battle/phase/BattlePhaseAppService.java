package com.gzc.just.play.last.war.sceneserver.battle.phase;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleCommandExecutor;

/**
 * battle phase 应用服务：统一承接选英雄、符文页、加载完成等战前 phase 入口桥接。
 */
public class BattlePhaseAppService implements InBattleService {

    private final BattleInfoService battleInfoService = new BattleInfoService();

    private final BattleUserInfoService battleUserInfoService = new BattleUserInfoService();

    private static final Logger LOGGER = LoggerFactory.getLogger(BattlePhaseAppService.class);

    BattleService battleService;

    BattleCommandExecutor battleCommandExecutor;

    /** 兼容历史测试：单测直接 new 本类后通过反射注入依赖。 */
    public BattlePhaseAppService() {
    }

    /** 由显式装配入口构造注入，SHALL NOT 由 Dagger 图构造。 */
    public BattlePhaseAppService(BattleService battleService, BattleCommandExecutor battleCommandExecutor) {
        this.battleService = battleService;
        this.battleCommandExecutor = battleCommandExecutor;
    }

    public void selectCharacter(Long userId, Long characterId, Integer heroTypeId) {
        if (userId == null || userId <= 0) {
            return;
        }

        final long uid = userId;
        final Long cid = characterId;
        final Integer hid = heroTypeId;
        battleCommandExecutor.executeInBattle(uid, new SelectCharacterAction(this, uid, cid, hid));
    }

    public void trySelectHero(Long userId, Integer heroId) {
        if (userId == null || userId <= 0) {
            return;
        }

        final long uid = userId;
        final int hid = heroId != null ? heroId : 0;
        battleCommandExecutor.executeInBattle(uid, new TrySelectHeroAction(this, uid, hid));
    }

    public void selectHero(Long userId, Integer heroId) {
        if (userId == null || userId <= 0) {
            return;
        }

        final long uid = userId;
        final int hid = heroId != null ? heroId : 0;
        battleCommandExecutor.executeInBattle(uid, new SelectHeroAction(this, uid, hid));
    }

    public void selectRunePage(Long userId, Integer runePageIndex) {
        if (userId == null || userId <= 0) {
            return;
        }

        final long uid = userId;
        final int page = runePageIndex != null ? runePageIndex : 0;
        battleCommandExecutor.executeInBattle(uid, new SelectRunePageAction(this, uid, page));
    }

    public void loadBattleComplete(Long userId) {
        if (userId == null || userId <= 0) {
            return;
        }

        final long uid = userId;
        battleCommandExecutor.executeInBattle(uid, new LoadBattleCompleteAction(this, uid));
    }

    void runLoadBattleComplete(BattleSession session, long uid) {
        try {
            BattleUserInfo userInfo = battleService.getPlayerBattleStats(uid);
            boolean shouldReplayReconnectWorld = userInfo != null && battleUserInfoService.getReconnected(userInfo);

            battleService.markPlayerLoadComplete(uid);

            BattleInfo currentBattle = battleService.getUserBattle(uid);
            boolean battleAlreadyPlaying = session.getBattleState() == BattleState.IN_PROGRESS
                || (currentBattle != null && battleInfoService.getStatus(currentBattle) == BattleState.IN_PROGRESS);
            if (shouldReplayReconnectWorld && battleAlreadyPlaying) {
                session.getCapabilityBundle().sendReconnectWorldSnapshots(uid);
                if (userInfo != null) {
                    userInfo.setReconnected(false);
                }
            }
        } catch (Exception e) {
            LOGGER.error("Exception in load-complete", e);
        }
    }

    void runSelectRunePage(BattleSession session, long uid, int page) {
        try {
            battleService.selectRunePage(uid, page);
        } catch (Exception e) {
            LOGGER.error("Exception in select-rune-page", e);
        }
    }

    void runSelectHero(BattleSession session, long uid, int hid) {
        try {
            boolean success = battleService.selectHero(uid, hid);
            if (!success && LOGGER.isDebugEnabled()) {
                LOGGER.debug("handleSelectHero rejected: userId={} heroId={}", uid, hid);
            }
        } catch (Exception e) {
            LOGGER.error("Exception in lock-hero", e);
        }
    }

    void runTrySelectHero(BattleSession session, long uid, int hid) {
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
    }

    void runSelectCharacter(BattleSession session, long uid, Long cid, Integer hid) {
        try {
            BattleUserInfo userInfo = battleService.getPlayerBattleStats(uid);
            if (userInfo != null) {
                battleUserInfoService.setCharacterId(userInfo, cid);
                userInfo.setCharacterTypeId(hid);
                userInfo.setHeroChoosed(true);
            }
        } catch (Exception e) {
            LOGGER.error("Exception in select-role", e);
        }
    }
}
