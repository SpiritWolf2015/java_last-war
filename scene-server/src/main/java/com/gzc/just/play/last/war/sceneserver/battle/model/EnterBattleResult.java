package com.gzc.just.play.last.war.sceneserver.battle.model;

import lombok.Getter;
import lombok.Setter;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 进入战斗结果封装（pojo 层）。
 *
 * <p>承载错误码、是否重连以及需要下发给客户端的重连信息 / 英雄列表 / 战斗状态变更。
 * 原为入站消息编排类的内部类，按四层契约拆分为顶层 pojo。成功判定见 {@link EnterBattleResultService}。
 */
@Getter
@Setter
public class EnterBattleResult implements InBattlePojo {

    private int errorCode;

    private boolean reconnect;

    private GSToGC.NotifyReconnectInfo reconnectInfo;

    private GSToGC.HeroList heroList;

    private GSToGC.BattleStateChange battleStateChange;

}
