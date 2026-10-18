package com.gzc.just.play.last.war.centralserver.match.list;

import com.gzc.just.play.last.war.centralserver.config.SMapLogicCfg;
import com.gzc.just.play.last.war.centralserver.match.team.MatchTeam;

/**
 * 匹配列表接口。
 *
 * 移植 C++ `ICSMatchList`（`BattleMatcher/IMatchList.h`）：每种 `EBattleMatchType`
 * 对应该类型的一份匹配列表，按 mapId 组织。
 */
public interface IMatchList {

    /**
     * 加入一支队伍（移植 `AddOneTeam`）：原件在此处会 `Switch(true)` 并广播匹配计数。
     */
    boolean addOneTeam(MatchTeam team);

    /**
     * 移除一支队伍（移植 `RemoveOneTeam`）：原件在此处会 `Switch(false)` 并广播匹配计数。
     */
    boolean removeOneTeam(MatchTeam team);

    /**
     * 周期推进匹配判定（移植 `Update`）。由调度器驱动，见阶段 4。
     */
    void update();

    /**
     * 对应的地图逻辑配置（C++ 的 `mMapLogicCfg`）。
     */
    SMapLogicCfg getMapLogicCfg();
}
