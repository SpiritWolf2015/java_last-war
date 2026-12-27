package com.gzc.just.play.last.war.sceneserver.battle.system;

import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUserInfoWriteDao;

/**
 * 战斗中用户信息的非标准布尔访问器与带 null 兜底写入服务。
 *
 * <p>{@link BattleUserInfo} 是纯数据载体，历史别名访问器与不变量按贫血化判据落在服务层。
 * boolean 字段 {@code isOffline/isAI/isObserver/isGM} 由 Lombok 生成
 * {@code isXxx/setXxx}，历史 {@code getXxx/setIsXxx} 别名及包装类型入参的 null 兜底
 * 由本服务承接。
 */
@BattleScope
public class BattleUserInfoService implements InBattleService {
    @Inject
    public BattleUserInfoService() {
    }

    /**
     * 离线标记，等价于历史 {@code getOffline()}。
     *
     * @param info 用户信息
     * @return 是否离线
     */
    public static boolean getOffline(BattleUserInfo info) {
        return info.isOffline();
    }

    /**
     * 重连标记，等价于历史 {@code getReconnected()}。
     *
     * @param info 用户信息
     * @return 是否已重连
     */
    public static boolean getReconnected(BattleUserInfo info) {
        return info.isReconnected();
    }

    /**
     * AI 标记，等价于历史 {@code getIsAI()}。
     *
     * @param info 用户信息
     * @return 是否 AI
     */
    public static boolean getIsAI(BattleUserInfo info) {
        return info.isAI();
    }

    /**
     * 观战标记，等价于历史 {@code getIsObserver()}。
     *
     * @param info 用户信息
     * @return 是否观战
     */
    public static boolean getIsObserver(BattleUserInfo info) {
        return info.isObserver();
    }

    /**
     * GM 标记，等价于历史 {@code getIsGM()}。
     *
     * @param info 用户信息
     * @return 是否 GM
     */
    public static boolean getIsGM(BattleUserInfo info) {
        return info.isGM();
    }

    /**
     * 已选英雄标记，等价于历史 {@code getHeroChoosed()}。
     *
     * @param info 用户信息
     * @return 是否已选英雄
     */
    public static boolean getHeroChoosed(BattleUserInfo info) {
        return info.isHeroChoosed();
    }

    /**
     * 加载完成标记，等价于历史 {@code getLoadComplete()}。
     *
     * @param info 用户信息
     * @return 是否加载完成
     */
    public static boolean getLoadComplete(BattleUserInfo info) {
        return info.isLoadComplete();
    }

    /**
     * 设置 AI 标记，等价于历史 {@code setIsAI()}。
     *
     * @param info 用户信息
     * @param value 目标值
     */
    public static void setIsAI(BattleUserInfo info, boolean value) {
        BattleUserInfoWriteDao.setAI(info, value);
    }

    /**
     * 设置观战标记，等价于历史 {@code setIsObserver()}。
     *
     * @param info 用户信息
     * @param value 目标值
     */
    public static void setIsObserver(BattleUserInfo info, boolean value) {
        BattleUserInfoWriteDao.setObserver(info, value);
    }

    /**
     * 设置 GM 标记，等价于历史 {@code setIsGM()}。
     *
     * @param info 用户信息
     * @param value 目标值
     */
    public static void setIsGM(BattleUserInfo info, boolean value) {
        BattleUserInfoWriteDao.setGM(info, value);
    }

    /**
     * 设置角色 ID，null 表示 0；写回前由 Long 窄化为 int。
     *
     * @param info 用户信息
     * @param characterId 角色 ID，可为 null
     */
    public static void setCharacterId(BattleUserInfo info, Long characterId) {
        BattleUserInfoWriteDao.setCharacterId(info, characterId != null ? characterId.intValue() : 0);
    }

    /**
     * 设置座位号，null 表示 0。
     *
     * @param info 用户信息
     * @param position 座位号，可为 null
     */
    public static void setPosition(BattleUserInfo info, Integer position) {
        BattleUserInfoWriteDao.setPosition(info, position != null ? position : 0);
    }
}
