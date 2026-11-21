package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** ReportAltarStrawSolderCommand：owner 线程内重入本方法。 */
public class ReportAltarStrawSolderCommand implements BattleCommand {

    /** 重入参数 playerGuid。 */
    private final long playerGuid;

    /** 重入参数 altarId。 */
    private final int altarId;

    /** 重入参数 monsterTypeId。 */
    private final int monsterTypeId;

    public ReportAltarStrawSolderCommand(long playerGuid, int altarId, int monsterTypeId) {
        this.playerGuid = playerGuid;
        this.altarId = altarId;
        this.monsterTypeId = monsterTypeId;
    }

    @Override
    public void execute(BattleSession session) {
        session.reportAltarStrawSolder(playerGuid, altarId, monsterTypeId);
    }
}
