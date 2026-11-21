package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** UpdateHeroPosCommand：owner 线程内重入本方法。 */
public class UpdateHeroPosCommand implements BattleCommand {

    /** 重入参数 heroObjGuid。 */
    private final long heroObjGuid;

    /** 重入参数 x。 */
    private final int x;

    /** 重入参数 z。 */
    private final int z;

    /** 重入参数 angle。 */
    private final int angle;

    public UpdateHeroPosCommand(long heroObjGuid, int x, int z, int angle) {
        this.heroObjGuid = heroObjGuid;
        this.x = x;
        this.z = z;
        this.angle = angle;
    }

    @Override
    public void execute(BattleSession session) {
        session.updateHeroPos(heroObjGuid, x, z, angle);
    }
}
