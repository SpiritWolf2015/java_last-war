package com.gzc.just.play.last.war.sceneserver.battle.phase;

import javax.inject.Inject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCommandAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePhaseContextAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleRuntimeStateDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUserInfoWriteDao;
import com.gzc.just.play.last.war.sceneserver.process.BattleServiceAccess;

/**
 * battle phase 应用服务：由每场战斗对象图持有，统一承接选英雄、符文页、加载完成等战前 phase 编排。
 */
@BattleScope
public class BattlePhaseAppService implements InBattleService {

    /** 战斗中用户信息 pojo 的具名更新入口，由编译期图注入。 */
    private final BattleUserInfoWriteDao battleUserInfoWriteDao;

    private final BattleInfoService battleInfoService;

    private final BattleUserInfoService battleUserInfoService;

    private static final Logger LOGGER = LoggerFactory.getLogger(BattlePhaseAppService.class);

    private final BattleServiceAccess battleService;

    /** 战斗命令入口窄接口。 */
    private final BattleCommandAccess commandAccess;

    /** 战斗运行态共享容器。 */
    private final BattleRuntimeStateDao stateDao;

    /** 本场战斗阶段上下文。 */
    private final BattlePhaseContextAccess context;

    /** 由每场战斗对象图构造注入进程级服务与本场窄接口。 */
    @Inject
    public BattlePhaseAppService(BattleServiceAccess battleService, BattleCommandAccess commandAccess,
        BattleRuntimeStateDao stateDao, BattlePhaseContextAccess context,
        BattleInfoService battleInfoService, BattleUserInfoService battleUserInfoService,
            BattleUserInfoWriteDao battleUserInfoWriteDao) {
        this.battleUserInfoWriteDao = battleUserInfoWriteDao;

        this.battleInfoService = battleInfoService;
        this.battleUserInfoService = battleUserInfoService;
        this.battleService = battleService;
        this.commandAccess = commandAccess;
        this.stateDao = stateDao;
        this.context = context;
    }

    public void selectCharacter(Long userId, Long characterId, Integer heroTypeId) {
        if (userId == null || userId <= 0) {
            return;
        }

        final long uid = userId;
        final Long cid = characterId;
        final Integer hid = heroTypeId;
        runSelectCharacter(uid, cid, hid);
    }

    public void trySelectHero(Long userId, Integer heroId) {
        if (userId == null || userId <= 0) {
            return;
        }

        final long uid = userId;
        final int hid = heroId != null ? heroId : 0;
        runTrySelectHero(uid, hid);
    }

    public void selectHero(Long userId, Integer heroId) {
        if (userId == null || userId <= 0) {
            return;
        }

        final long uid = userId;
        final int hid = heroId != null ? heroId : 0;
        runSelectHero(uid, hid);
    }

    public void selectRunePage(Long userId, Integer runePageIndex) {
        if (userId == null || userId <= 0) {
            return;
        }

        final long uid = userId;
        final int page = runePageIndex != null ? runePageIndex : 0;
        runSelectRunePage(uid, page);
    }

    public void loadBattleComplete(Long userId) {
        if (userId == null || userId <= 0) {
            return;
        }

        final long uid = userId;
        runLoadBattleComplete(uid);
    }

    private void runLoadBattleComplete(long uid) {
        try {
            BattleUserInfo userInfo = battleService.getPlayerBattleStats(uid);
            boolean shouldReplayReconnectWorld = userInfo != null && battleUserInfoService.getReconnected(userInfo);

            battleService.markPlayerLoadComplete(uid, context);

            BattleInfo currentBattle = stateDao.queryBattleInfo();
            boolean battleAlreadyPlaying = stateDao.queryBattleState() == BattleState.IN_PROGRESS
                || (currentBattle != null && battleInfoService.getStatus(currentBattle) == BattleState.IN_PROGRESS);
            if (shouldReplayReconnectWorld && battleAlreadyPlaying) {
                commandAccess.sendReconnectWorldSnapshots(uid);
                if (userInfo != null) {
                    battleUserInfoWriteDao.setReconnected(userInfo, false);
                }
            }
        } catch (Exception e) {
            LOGGER.error("Exception in load-complete", e);
        }
    }

    private void runSelectRunePage(long uid, int page) {
        try {
            battleService.selectRunePage(uid, page);
        } catch (Exception e) {
            LOGGER.error("Exception in select-rune-page", e);
        }
    }

    private void runSelectHero(long uid, int hid) {
        try {
            boolean success = battleService.selectHero(uid, hid);
            if (!success && LOGGER.isDebugEnabled()) {
                LOGGER.debug("handleSelectHero rejected: userId={} heroId={}", uid, hid);
            }
        } catch (Exception e) {
            LOGGER.error("Exception in lock-hero", e);
        }
    }

    private void runTrySelectHero(long uid, int hid) {
        try {
            boolean success = battleService.trySelectHero(uid, hid, context);
            if (!success) {
                LOGGER.warn(
                    "handleTrySelectHero: battleService.trySelectHero returned false for userId={} heroId={}", uid,
                    hid);
            }
        } catch (Exception e) {
            LOGGER.error("Exception in try-select-hero", e);
        }
    }

    private void runSelectCharacter(long uid, Long cid, Integer hid) {
        try {
            BattleUserInfo userInfo = battleService.getPlayerBattleStats(uid);
            if (userInfo != null) {
                battleUserInfoService.setCharacterId(userInfo, cid);
                battleUserInfoWriteDao.setCharacterTypeId(userInfo, hid);
                battleUserInfoWriteDao.setHeroChoosed(userInfo, true);
            }
        } catch (Exception e) {
            LOGGER.error("Exception in select-role", e);
        }
    }
}
