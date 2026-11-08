package com.gzc.just.play.last.war.sceneserver.battle.model;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 进入战斗结果封装（pojo 层）。
 *
 * <p>承载错误码、是否重连以及需要下发给客户端的重连信息 / 英雄列表 / 战斗状态变更。
 * 原为入站消息编排类的内部类，按四层契约拆分为顶层 pojo。
 */
public class EnterBattleResult implements InBattlePojo {

    private static final int ERR_OK = 0;

    private int errorCode;

    private boolean reconnect;

    private GSToGC.NotifyReconnectInfo reconnectInfo;

    private GSToGC.HeroList heroList;

    private GSToGC.BattleStateChange battleStateChange;

    public int getErrorCode() {
        return errorCode;
    }

    public void setErrorCode(int errorCode) {
        this.errorCode = errorCode;
    }

    public boolean isReconnect() {
        return reconnect;
    }

    public void setReconnect(boolean reconnect) {
        this.reconnect = reconnect;
    }

    public GSToGC.NotifyReconnectInfo getReconnectInfo() {
        return reconnectInfo;
    }

    public void setReconnectInfo(GSToGC.NotifyReconnectInfo reconnectInfo) {
        this.reconnectInfo = reconnectInfo;
    }

    public GSToGC.HeroList getHeroList() {
        return heroList;
    }

    public void setHeroList(GSToGC.HeroList heroList) {
        this.heroList = heroList;
    }

    public GSToGC.BattleStateChange getBattleStateChange() {
        return battleStateChange;
    }

    public void setBattleStateChange(GSToGC.BattleStateChange battleStateChange) {
        this.battleStateChange = battleStateChange;
    }

    public boolean isSuccess() {
        return errorCode == ERR_OK;
    }
}
