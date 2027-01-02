package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleInfoWriteDao;

/**
 * 战斗信息的状态别名、派生计算与带 null 兜底的写入服务。
 *
 * <p>{@link BattleInfo} 是纯数据载体，历史别名访问器与不变量按贫血化判据落在服务层。
 * 状态字段 {@code battleStatus} 由 Lombok 生成 {@code getBattleStatus/setBattleStatus}，
 * 历史别名 {@code getStatus/setStatus} 及派生结果由本服务承接。
 */
public final class BattleInfoService implements InBattleService, BattleInfoAccess {
    /** 战斗信息 pojo 的具名更新入口，由编译期图注入。 */
    private final BattleInfoWriteDao battleInfoWriteDao;

    /** 由编译期图构造。 */
    @Inject
    public BattleInfoService(BattleInfoWriteDao battleInfoWriteDao) {
        this.battleInfoWriteDao = battleInfoWriteDao;
    }

    /**
     * 获取战斗状态，等价于历史 {@code getStatus()}。
     *
     * @param battle 战斗信息
     * @return 当前战斗状态
     */
    public BattleState getStatus(BattleInfo battle) {
        return battle.getBattleStatus();
    }

    /**
     * 设置战斗状态，等价于历史 {@code setStatus()}。
     *
     * @param battle 战斗信息
     * @param status 目标战斗状态
     */
    public void setStatus(BattleInfo battle, BattleState status) {
        battleInfoWriteDao.setBattleStatus(battle, status);
    }

    /**
     * 判定是否满员：上限为正且当前玩家数已达到上限。
     *
     * @param battle 战斗信息
     * @return 满员返回 true
     */
    public boolean isFull(BattleInfo battle) {
        return battle.getMaxPlayers() > 0
            && battle.getPlayerInfos().size() >= battle.getMaxPlayers();
    }

    /**
     * 当前玩家数量。
     *
     * @param battle 战斗信息
     * @return 玩家数
     */
    public int getPlayerCount(BattleInfo battle) {
        return battle.getPlayerInfos().size();
    }

    /**
     * 加入一名玩家，null 入参直接忽略。
     *
     * @param battle 战斗信息
     * @param userInfo 待加入的玩家信息
     */
    public void addBattleUser(BattleInfo battle, BattleUserInfo userInfo) {
        if (userInfo == null) {
            return;
        }
        battle.getPlayerInfos().put(userInfo.getUserId(), userInfo);
    }

    /**
     * 按 userId 查找玩家信息，等价于历史 {@code getUserBattleInfo(long)}；
     * 供 {@code LongFunction<BattleUserInfo>} 形式的方法引用替代使用。
     *
     * @param battle 战斗信息
     * @param userId 玩家 ID
     * @return 对应玩家信息，不存在返回 null
     */
    public BattleUserInfo getUserBattleInfo(BattleInfo battle, long userId) {
        return battle.getPlayerInfos().get(userId);
    }

    /**
     * 战斗时长（毫秒）；startTime 与 endTime 均有效时返回差值，否则返回 0。
     *
     * @param battle 战斗信息
     * @return 战斗时长，无效时返回 0
     */
    public long getDuration(BattleInfo battle) {
        long startTime = battle.getStartTime();
        long endTime = battle.getEndTime();
        if (startTime > 0 && endTime > 0) {
            return endTime - startTime;
        }
        return 0;
    }

    /**
     * 由时长反推 endTime；负值下限为 0，startTime 未设置时不写入。
     *
     * @param battle 战斗信息
     * @param duration 战斗时长（毫秒）
     */
    public void setDuration(BattleInfo battle, long duration) {
        long normalized = Math.max(0, duration);
        long startTime = battle.getStartTime();
        if (startTime > 0) {
            battleInfoWriteDao.setEndTime(battle, startTime + normalized);
        }
    }

    /**
     * 设置状态开始时间（写入 startTime）。
     *
     * @param battle 战斗信息
     * @param time 状态开始时间（毫秒）
     */
    public void setStateStartTime(BattleInfo battle, long time) {
        battleInfoWriteDao.setStartTime(battle, time);
    }

    /**
     * 设置最大人数，null 表示 0（不设上限）。
     *
     * @param battle 战斗信息
     * @param maxPlayers 最大人数，可为 null
     */
    public void setMaxPlayers(BattleInfo battle, Integer maxPlayers) {
        battleInfoWriteDao.setMaxPlayers(battle, maxPlayers != null ? maxPlayers : 0);
    }

    /**
     * 设置加载截止时间，null 表示 0（不启用）。
     *
     * @param battle 战斗信息
     * @param loadingDeadline 加载截止时间（毫秒），可为 null
     */
    public void setLoadingDeadline(BattleInfo battle, Long loadingDeadline) {
        battleInfoWriteDao.setLoadingDeadline(battle, loadingDeadline != null ? loadingDeadline : 0L);
    }

    /**
     * 设置地图 ID，null 表示 0。
     *
     * @param battle 战斗信息
     * @param mapId 地图 ID，可为 null
     */
    public void setMapId(BattleInfo battle, Integer mapId) {
        battleInfoWriteDao.setMapId(battle, mapId != null ? mapId : 0);
    }

    /** getBattleId 的具名入口。 */
    public long getBattleId(BattleInfo pojo) {
        return pojo.getBattleId();
    }
}
