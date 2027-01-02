package com.gzc.just.play.last.war.sceneserver.battle.model;

/**
 * 战斗信息只读视图（无契约）：供进程级注册表以不透明句柄持有，
 * 只暴露战斗状态查询，SHALL NOT 声明三套作用域契约。
 */
public interface BattleInfoView {

    /** 返回战斗状态。 */
    BattleState getBattleStatus();
}
