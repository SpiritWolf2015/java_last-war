package com.gzc.just.play.last.war.sceneserver.ai.robot;

import com.gzc.just.play.last.war.protobuf.gc.gctoss.GCToSS;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.world.HeroRuntime;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

import java.util.List;
import java.util.Random;

/**
 * 对齐 C++ `CSSBTreeAct_MoveByPath`：沿配置路径移动（进攻/回家）。
 * <p>
 * - parameters[0] == 1：进攻（forward）
 * - parameters[0] == 2：回家（backward）
 */
public class RobotMoveByPathAction extends ActionNode {

    private static final long MOVE_COOLDOWN_MS = 350;

    /** C++ CanWatch(500, bornPos) 的近似：在出生点 500 范围内认为“在家”。 */
    private static final double HOME_RANGE2 = 500.0 * 500.0;

    /** 认为已到达某个路径点的距离阈值（平方）。 */
    private static final double REACH_NODE_DIST2 = 1.0 * 1.0;

    private final int mode;

    private long lastMoveAt = 0;

    public RobotMoveByPathAction(String name, int mode) {
        super(name);
        this.mode = mode;
    }

    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        BattleSession session = RobotBtUtil.sessionOf(unit);
        if (session == null || unit == null || unit.isDead()) {
            return Result.FAILURE;
        }

        Long playerGuid = RobotBtUtil.playerGuidOf(session, unit);
        if (playerGuid == null || playerGuid <= 0) {
            return Result.FAILURE;
        }

        Integer mapIdObj = session.getMapId();
        int mapId = mapIdObj != null ? mapIdObj : 0;

        GameObjectCamp camp = unit.getCamp();
        int campId = camp != null ? camp.getCode() : 0;

        List<List<Position>> paths = RobotAiConfigManager.getInstance().getPathVec(mapId, campId);
        if (paths == null || paths.isEmpty()) {
            return Result.FAILURE;
        }

        long now = System.currentTimeMillis();
        if (now - lastMoveAt < MOVE_COOLDOWN_MS) {
            return Result.RUNNING;
        }

        // 选择“最近的路径点”，然后按模式选择前/后一个节点。
        NearestNode nearest = findNearestPathNode(unit, paths);
        if (nearest == null) {
            return Result.FAILURE;
        }

        int pathIndex = nearest.pathIndex;
        int nodeIndex = nearest.nodeIndex;

        if (mode == 1) {
            // 进攻：如果在家则随机选一条路从 0 号节点开始，否则从最近点的下一个点开始。
            if (isAtHome(session, unit)) {
                Random rng = session.getRandom();
                int choose = (rng != null) ? rng.nextInt(paths.size()) : (int) (Math.random() * paths.size());
                pathIndex = Math.max(0, Math.min(paths.size() - 1, choose));
                nodeIndex = 0;
            } else {
                List<Position> p = paths.get(pathIndex);
                if (p != null && nodeIndex < p.size() - 1) {
                    nodeIndex++;
                }
            }
        } else if (mode == 2) {
            // 回家：从最近点的前一个点开始。
            List<Position> p = paths.get(pathIndex);
            if (p != null && nodeIndex > 0) {
                nodeIndex--;
            }
        }


        List<Position> path = paths.get(pathIndex);
        if (path == null || path.isEmpty()) {
            return Result.FAILURE;
        }
        nodeIndex = Math.max(0, Math.min(path.size() - 1, nodeIndex));
        Position dest = path.get(nodeIndex);
        if (dest == null) {
            return Result.FAILURE;
        }

        // 如果已经很接近目标点，则认为“本次动作完成”。
        if (dist2(unit, dest) <= REACH_NODE_DIST2) {
            return Result.SUCCESS;
        }

        GCToSS.MoveTar move = GCToSS.MoveTar.newBuilder()
                .setPos(GCToSS.Pos.newBuilder().setX((float) dest.getX()).setZ((float) dest.getZ()).build())
                .build();

        session.submitMessage(playerGuid, GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMovePos_VALUE, move.toByteArray());
        lastMoveAt = now;
        return Result.RUNNING;
    }

    private static boolean isAtHome(BattleSession session, GameUnit unit) {
        if (session == null || unit == null) {
            return false;
        }
        HeroRuntime rt = session.getHeroRuntime(unit.getObjectId());
        if (rt == null) {
            return false;
        }
        double dx = unit.getPosX() - rt.getBornX();
        double dz = unit.getPosZ() - rt.getBornZ();
        return (dx * dx + dz * dz) <= HOME_RANGE2;
    }

    private static double dist2(GameUnit unit, Position p) {
        double dx = unit.getPosX() - p.getX();
        double dz = unit.getPosZ() - p.getZ();
        return dx * dx + dz * dz;
    }

    private static final class NearestNode {
        final int pathIndex;
        final int nodeIndex;

        private NearestNode(int pathIndex, int nodeIndex) {
            this.pathIndex = pathIndex;
            this.nodeIndex = nodeIndex;
        }
    }


    private static NearestNode findNearestPathNode(GameUnit unit, List<List<Position>> paths) {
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

        if (bestPath < 0) {
            return null;
        }
        return new NearestNode(bestPath, bestNode);

    }
}
