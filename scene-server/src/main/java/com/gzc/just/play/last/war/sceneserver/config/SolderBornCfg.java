package com.gzc.just.play.last.war.sceneserver.config;

import java.util.List;

import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;

/**
 * 兵线出兵配置（对齐 C++ {@code SMapSolderInfoCfg}，{@code FBAll_Const.h:3270-3305}）。
 *
 * <p>字段与 {@code SS_MapBaseConfig.xml} 的对应关系（读取见 {@code SSCfgMgrExt.cpp:202-300}）：
 * <ul>
 *   <li>{@code WayID} → {@code pathId}（外层 mapId + 本字段就是 C++ 的二级键）</li>
 *   <li>{@code BaseID} → {@code baseBuildIdx}</li>
 *   <li>{@code BatmanTotal} → {@code totalSolder}</li>
 *   <li>{@code BatchBatmanInterval} → {@code solderTimeSpaceMillis}（C++ {@code solderTimeSpaceCfg}，轮间隔 30000）</li>
 *   <li>{@code SingleBatmanInterval} → {@code everyTimeSpaceMillis}（C++ {@code everyTimeSpace}，单只间隔 1000）</li>
 *   <li>{@code SiegeVehicles} → {@code chariotSolderBornTimes}（C++ {@code charSolderBornTimes}，4）</li>
 *   <li>{@code BatmanID} → {@code solderIdx}（逗号分隔，如 20012,20012,20012,20013）</li>
 *   <li>{@code SiegeVehiclesID} → {@code chariotSolderIdx}（20021 / 20020）</li>
 *   <li>{@code SuperBatmanID} → {@code superSolderIdx}（20018,20018,20018,20019）</li>
 *   <li>{@code BatmanOrientation} → {@code bornDir}</li>
 *   <li>{@code SoliderBornPoint} → {@code bornPos}</li>
 *   <li>{@code SuperBatmanAltar} → {@code superAltarIdx}（打爆这些祭坛才出超级兵）</li>
 *   <li>{@code SuperBatmanWay} → {@code superSolderPathId}（C++ {@code mSuperSolderCfg.pathId}）</li>
 * </ul>
 */
public record SolderBornCfg(
    int pathId,
    int baseBuildIdx,
    int totalSolder,
    long solderTimeSpaceMillis,
    long everyTimeSpaceMillis,
    int chariotSolderBornTimes,
    List<Integer> solderIdx,
    int chariotSolderIdx,
    List<Integer> superSolderIdx,
    Vector3 bornDir,
    Position bornPos,
    List<Integer> superAltarIdx,
    int superSolderPathId) {
    /** 按 {@code curtBornSolderPos} 取普通兵种。 */
    public int solderIdxAt(int pos) {
        return pick(solderIdx, pos);
    }

    /** 按 {@code curtBornSolderPos} 取超级兵兵种。 */
    public int superSolderIdxAt(int pos) {
        return pick(superSolderIdx, pos);
    }

    /**
     * 对齐 C++ {@code solderIdxCfg[curtBornSolderPos]}：配置里 {@code BatmanTotal} 与 {@code BatmanID}
     * 个数一致，正常不会越界；越界时钳到最后一个元素而不是抛异常。
     */
    private static int pick(List<Integer> list, int pos) {
        if (list == null || list.isEmpty()) {
            return 0;
        }
        int idx = Math.max(0, pos);
        if (idx >= list.size()) {
            idx = list.size() - 1;
        }
        Integer value = list.get(idx);
        return value == null ? 0 : value;
    }
}
