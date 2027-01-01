package com.gzc.just.play.last.war.sceneserver.move.astar;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.process.dao.ProcessAStarPathResultWriteDao;

@DisplayName("tri-block：寻路近似 vs 移动精确判定（验收回归）")
class TriBlockAStarApproximationTest {

    @Test
    @DisplayName("A* 阶段不使用 tri-block：全 tri-block 地图仍可寻路，但 isStaticBlockedAt 可命中三角阻挡")
    void aStarIgnoresTriBlockButStaticBlockedAtIsPrecise() {
        int w = 6;
        int h = 1;
        List<Boolean> blocked = new ArrayList<>(Collections.nCopies(w * h, Boolean.FALSE));
        List<TriBlockDir> tri = new ArrayList<>(Collections.nCopies(w * h, TriBlockDir.NONE));
        for (int i = 0; i < tri.size(); i++) {
            tri.set(i, TriBlockDir.RIGHT_BELOW);
        }

        GridNavMap map = new GridNavMap(0.0, 0.0, 1.0, w, h, blocked, tri);

        // 1) 格子级：不应因为 tri-block 把整格判为阻挡（对齐 C++ A* 只看 staticBlockArray 的语义）
        for (int x = 0; x < w; x++) {
            assertFalse(map.isStaticBlocked(x, 0), "cell should be walkable in A* stage: x=" + x);
        }

        // 2) 世界坐标点级：落在阻挡三角内应为 blocked（对齐 C++ IfStaticImpact 三角判定）
        for (int x = 0; x < w; x++) {
            double px = x + 0.2;
            double pz = 0.2;
            assertTrue(map.isStaticBlockedAt(px, pz), "point should be tri-blocked: x=" + x);
        }

        // 3) A* 寻路：应成功穿过这些格子
        AStarPathFinder finder = new AStarPathFinder(new ProcessAStarPathResultWriteDao());
        Options opt = new Options();
        AStarPathResult r = finder.findPath(map, 0, 0, w - 1, 0, true, (cx, cy) -> false, opt);
        assertTrue(r.isSuccess());
        assertNotNull(r.getPath());
        assertFalse(r.getPath().isEmpty());
    }
}
