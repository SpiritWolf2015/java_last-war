package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 超级兵出兵状态（对齐 C++ `SSSolderSev` 超级兵出兵标记）。
 * 当祭坛被摧毁后，记录对应的兵线路径和已摧毁的祭坛信息。
 */
public class SuperSolderState {
    final int pathId;

    /** 已摧毁的祭坛 objGuid 列表。 */
    final Set<Integer> brokenAltarObjGuids = new HashSet<>();

    /** 已摧毁的祭坛索引列表（对齐 C++ `tAltarIdx`）。 */
    final Set<Integer> brokenAltarIdx = new HashSet<>();

    /** 标记时间。 */
    final long markTimeMillis;

    /** 是否已解锁超级兵（对齐 C++ `SMapCurtBornSolderInfo::bSuperState`）。 */
    boolean superUnlocked;

    SuperSolderState(int pathId, int firstAltarObjGuid, List<Integer> firstAltarIdx, long markTimeMillis) {
        this.pathId = pathId;
        this.brokenAltarObjGuids.add(firstAltarObjGuid);
        if (firstAltarIdx != null) {
            this.brokenAltarIdx.addAll(firstAltarIdx);
        }
        this.markTimeMillis = markTimeMillis;
    }

    void addBrokenAltar(int altarObjGuid, List<Integer> altarIdx) {
        this.brokenAltarObjGuids.add(altarObjGuid);
        if (altarIdx != null) {
            this.brokenAltarIdx.addAll(altarIdx);
        }
    }
}
