package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** InitHeroRuntimeCommand：owner 线程内重入本方法。 */
public class InitHeroRuntimeCommand implements BattleCommand {

    /** 重入参数 heroObjGuid。 */
    private final long heroObjGuid;

    /** 重入参数 camp。 */
    private final int camp;

    /** 重入参数 heroTypeId。 */
    private final int heroTypeId;

    /** 重入参数 x。 */
    private final int x;

    /** 重入参数 z。 */
    private final int z;

    /** 重入参数 angle。 */
    private final int angle;

    public InitHeroRuntimeCommand(long heroObjGuid, int camp, int heroTypeId, int x, int z, int angle) {
        this.heroObjGuid = heroObjGuid;
        this.camp = camp;
        this.heroTypeId = heroTypeId;
        this.x = x;
        this.z = z;
        this.angle = angle;
    }

    @Override
    public void execute(BattleSession session) {
        session.initHeroRuntime(heroObjGuid, camp, heroTypeId, x, z, angle);
    }
}
