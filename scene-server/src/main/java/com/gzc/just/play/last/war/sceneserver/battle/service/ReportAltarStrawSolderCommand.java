package com.gzc.just.play.last.war.sceneserver.battle.service;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleCommand;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;

/** 祭坛上报 command：委托战斗根对象上报。 */
public class ReportAltarStrawSolderCommand implements BattleCommand {

    /** 用户 ID。 */
    private final long uid;

    /** 祭坛 ID。 */
    private final int altarId;

    /** 对象类型。 */
    private final int objType;

    public ReportAltarStrawSolderCommand(long uid, int altarId, int objType) {
        this.uid = uid;
        this.altarId = altarId;
        this.objType = objType;
    }

    @Override
    public void execute(BattleSession session) {
        session.reportAltarStrawSolder(uid, altarId, objType);
    }
}
