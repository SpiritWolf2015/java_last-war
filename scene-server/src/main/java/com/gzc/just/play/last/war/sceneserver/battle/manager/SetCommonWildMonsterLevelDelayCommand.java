package com.gzc.just.play.last.war.sceneserver.battle.manager;

/** SetCommonWildMonsterLevelDelayCommand：owner 线程内重入本方法。 */
public class SetCommonWildMonsterLevelDelayCommand implements BattleCommand {

    /** 重入参数 level。 */
    private final int level;

    /** 重入参数 delayMillis。 */
    private final long delayMillis;

    public SetCommonWildMonsterLevelDelayCommand(int level, long delayMillis) {
        this.level = level;
        this.delayMillis = delayMillis;
    }

    @Override
    public void execute(BattleSession session) {
        session.setCommonWildMonsterLevelDelay(level, delayMillis);
    }
}
