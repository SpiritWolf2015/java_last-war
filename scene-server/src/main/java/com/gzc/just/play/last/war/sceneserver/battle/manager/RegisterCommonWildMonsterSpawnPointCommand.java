package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.List;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;

/** RegisterCommonWildMonsterSpawnPointCommand：owner 线程内重入本方法。 */
public class RegisterCommonWildMonsterSpawnPointCommand implements BattleCommand {

    /** 重入参数 pointId。 */
    private final int pointId;

    /** 重入参数 level。 */
    private final int level;

    /** 重入参数 npcTypeIds。 */
    private final List<Integer> npcTypeIds;

    /** 重入参数 num。 */
    private final int num;

    /** 重入参数 random。 */
    private final boolean random;

    /** 重入参数 bornPos。 */
    private final Position bornPos;

    /** 重入参数 bornDir。 */
    private final Vector3 bornDir;

    /** 重入参数 refreshTimeMillis。 */
    private final long refreshTimeMillis;

    public RegisterCommonWildMonsterSpawnPointCommand(
        int pointId,
        int level,
        List<Integer> npcTypeIds,
        int num,
        boolean random,
        Position bornPos,
        Vector3 bornDir,
        long refreshTimeMillis) {
        this.pointId = pointId;
        this.level = level;
        this.npcTypeIds = npcTypeIds;
        this.num = num;
        this.random = random;
        this.bornPos = bornPos;
        this.bornDir = bornDir;
        this.refreshTimeMillis = refreshTimeMillis;
    }

    @Override
    public void execute(BattleSession session) {
        session.registerCommonWildMonsterSpawnPoint(
            pointId, level, npcTypeIds, num, random, bornPos, bornDir, refreshTimeMillis);
    }
}
