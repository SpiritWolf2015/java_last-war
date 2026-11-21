package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** BindChildSightObjectCommand：owner 线程内重入本方法。 */
public class BindChildSightObjectCommand implements BattleCommand {

    /** 重入参数 parentObjGuid。 */
    private final long parentObjGuid;

    /** 重入参数 childObjGuid。 */
    private final long childObjGuid;

    public BindChildSightObjectCommand(long parentObjGuid, long childObjGuid) {
        this.parentObjGuid = parentObjGuid;
        this.childObjGuid = childObjGuid;
    }

    @Override
    public void execute(BattleSession session) {
        session.bindChildSightObject(parentObjGuid, childObjGuid);
    }
}
