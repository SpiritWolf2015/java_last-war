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
 * 瀵归綈 C++ `CSSBTreeAct_MoveByPath`锛氭部閰嶇疆璺緞绉诲姩锛堣繘鏀?鍥炲锛夈€?
 * <p>
 * - parameters[0] == 1锛氳繘鏀伙紙forward锛?
 * - parameters[0] == 2锛氬洖瀹讹紙backward锛?
 */
public class RobotMoveByPathAction extends ActionNode {

    private static final long MOVE_COOLDOWN_MS = 350;

    /** C++ CanWatch(500, bornPos) 鐨勮繎浼硷細鍦ㄥ嚭鐢熺偣 500 鑼冨洿鍐呰涓衡€滃湪瀹垛€濄€?*/
    private static final double HOME_RANGE2 = 500.0 * 500.0;

    /** 璁や负宸插埌杈炬煇涓矾寰勭偣鐨勮窛绂婚槇鍊硷紙骞虫柟锛夈€?*/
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

        long now = RobotBtUtil.nowMillis(session, unit);
        if (now - lastMoveAt < MOVE_COOLDOWN_MS) {
            return Result.RUNNING;
        }

        // 閫夋嫨鈥滄渶杩戠殑璺緞鐐光€濓紝鐒跺悗鎸夋ā寮忛€夋嫨鍓?鍚庝竴涓妭鐐广€?
        NearestNode nearest = findNearestPathNode(unit, paths);
        if (nearest == null) {
            return Result.FAILURE;
        }

        int pathIndex = nearest.pathIndex;
        int nodeIndex = nearest.nodeIndex;

        if (mode == 1) {
            // 杩涙敾锛氬鏋滃湪瀹跺垯闅忔満閫変竴鏉¤矾浠?0 鍙疯妭鐐瑰紑濮嬶紝鍚﹀垯浠庢渶杩戠偣鐨勪笅涓€涓偣寮€濮嬨€?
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
            // 鍥炲锛氫粠鏈€杩戠偣鐨勫墠涓€涓偣寮€濮嬨€?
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

        // 濡傛灉宸茬粡寰堟帴杩戠洰鏍囩偣锛屽垯璁や负鈥滄湰娆″姩浣滃畬鎴愨€濄€?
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

