package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.List;
import java.util.Random;
import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.ai.robot.NearestNode;
import com.gzc.just.play.last.war.sceneserver.ai.robot.PathSelection;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConsts;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleConfigLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerIntentLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroRuntime;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessGameObjectCampQueryDao;

/**
 * `MoveByPath(90005)` 的共享路径辅助逻辑。
 */
@BattleScope
public class RobotPathRuntimeService implements InBattleService {

    /** 阵营编码查询 dao，由编译期图注入。 */
    private final ProcessGameObjectCampQueryDao processGameObjectCampQueryDao;

    @Inject
    public RobotPathRuntimeService(ProcessGameObjectCampQueryDao processGameObjectCampQueryDao) {
        this.processGameObjectCampQueryDao = processGameObjectCampQueryDao;
    }

    public PathSelection selectInitialPathTarget(BattleIdentityAccess identity, BattleConfigLookup config,
        BattlePlayerIntentLookup intent, GameUnit unit, int mode) {
        if (identity == null || unit == null || unit.isDead()) {
            return null;
        }

        List<List<Position>> paths = getPathVec(identity, config, unit);
        if (paths == null || paths.isEmpty()) {
            return null;
        }

        var switchKey = mode;
        if (switchKey == 1) {
            return selectForwardTarget(identity, intent, unit, paths);
        } else if (switchKey == 2) {
            return selectBackwardTarget(unit, paths);
        }
        return null;
    }

    public Position resolveNodePosition(BattleIdentityAccess identity, BattleConfigLookup config,
        GameUnit unit, int pathIndex, int nodeIndex) {
        List<Position> path = resolvePath(identity, config, unit, pathIndex);
        if (path == null || nodeIndex < 0 || nodeIndex >= path.size()) {
            return null;
        }
        return path.get(nodeIndex);
    }

    public Integer resolveNextNodeIndex(BattleIdentityAccess identity, BattleConfigLookup config,
        GameUnit unit,
        int pathIndex,
        int currentNodeIndex,
        boolean forward) {
        List<Position> path = resolvePath(identity, config, unit, pathIndex);
        if (path == null || path.isEmpty()) {
            return null;
        }
        if (forward) {
            int next = currentNodeIndex + 1;
            return next < path.size() ? next : null;
        }
        int next = currentNodeIndex - 1;
        return next >= 0 ? next : null;
    }

    public boolean hasReachedNode(GameUnit unit, Position nodePos) {
        if (unit == null || nodePos == null) {
            return false;
        }
        return dist2(unit, nodePos) <= RobotAiConsts.PATH_NODE_REACH_DIST2;
    }

    private PathSelection selectForwardTarget(BattleIdentityAccess identity,
        BattlePlayerIntentLookup intent, GameUnit unit, List<List<Position>> paths) {
        int pathIndex;
        int nodeIndex;
        if (isAtHome(intent, unit)) {
            Random rng = identity.getRandom();
            int choose = rng != null ? rng.nextInt(paths.size()) : 0;
            pathIndex = Math.max(0, Math.min(paths.size() - 1, choose));
            nodeIndex = 0;
        } else {
            NearestNode nearest = findNearestPathNode(unit, paths);
            if (nearest == null) {
                return null;
            }
            pathIndex = nearest.pathIndex;
            nodeIndex = nearest.nodeIndex;
        }

        List<Position> path = resolvePath(paths, pathIndex);
        if (path == null || path.isEmpty()) {
            return null;
        }
        if (nodeIndex < path.size() - 1) {
            nodeIndex++;
        }
        return new PathSelection(pathIndex, nodeIndex, true, path.get(nodeIndex));
    }

    private PathSelection selectBackwardTarget(GameUnit unit, List<List<Position>> paths) {
        NearestNode nearest = findNearestPathNode(unit, paths);
        if (nearest == null) {
            return null;
        }
        int pathIndex = nearest.pathIndex;
        int nodeIndex = nearest.nodeIndex;
        if (nodeIndex > 0) {
            nodeIndex--;
        }
        List<Position> path = resolvePath(paths, pathIndex);
        if (path == null || path.isEmpty()) {
            return null;
        }
        return new PathSelection(pathIndex, nodeIndex, false, path.get(nodeIndex));
    }

    private List<List<Position>> getPathVec(BattleIdentityAccess identity,
        BattleConfigLookup config, GameUnit unit) {
        if (identity == null || unit == null) {
            return java.util.Collections.emptyList();
        }
        Integer mapIdObj = identity.getMapId();
        int mapId = mapIdObj != null ? mapIdObj : 0;
        GameObjectCamp camp = unit.getCamp();
        int campId = camp != null ? processGameObjectCampQueryDao.queryCode(camp) : 0;
        return config.getRobotAiConfig().getPathVec(mapId, campId);
    }

    private List<Position> resolvePath(BattleIdentityAccess identity,
        BattleConfigLookup config, GameUnit unit, int pathIndex) {
        return resolvePath(getPathVec(identity, config, unit), pathIndex);
    }

    private List<Position> resolvePath(List<List<Position>> paths, int pathIndex) {
        if (paths == null || pathIndex < 0 || pathIndex >= paths.size()) {
            return null;
        }
        List<Position> path = paths.get(pathIndex);
        return path == null || path.isEmpty() ? null : path;
    }

    private boolean isAtHome(BattlePlayerIntentLookup intent, GameUnit unit) {
        if (intent == null || unit == null) {
            return false;
        }
        HeroRuntime rt = intent.getHeroRuntime(unit.getObjectId());
        if (rt == null) {
            return false;
        }
        double dx = unit.getPosX() - rt.getBornX();
        double dz = unit.getPosZ() - rt.getBornZ();
        return dx * dx + dz * dz <= RobotAiConsts.HOME_RANGE2;
    }

    private double dist2(GameUnit unit, Position p) {
        double dx = unit.getPosX() - p.getX();
        double dz = unit.getPosZ() - p.getZ();
        return dx * dx + dz * dz;
    }

    private NearestNode findNearestPathNode(GameUnit unit, List<List<Position>> paths) {
        if (unit == null || paths == null || paths.isEmpty()) {
            return null;
        }

        int bestPath = -1;
        int bestNode = -1;
        double bestD2 = 0.0;

        for (int pi = 0; pi < paths.size(); pi++) {
            List<Position> path = paths.get(pi);
            if (path == null || path.isEmpty()) {
                continue;
            }
            for (int ni = 0; ni < path.size(); ni++) {
                Position p = path.get(ni);
                if (p == null) {
                    continue;
                }
                double d2 = dist2(unit, p);
                if (bestPath < 0 || d2 < bestD2) {
                    bestPath = pi;
                    bestNode = ni;
                    bestD2 = d2;
                }
            }
        }

        return bestPath < 0 ? null : new NearestNode(bestPath, bestNode);
    }

}
