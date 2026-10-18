package com.gzc.just.play.last.war.centralserver.match.list;

import com.gzc.just.play.last.war.centralserver.match.team.EBattleMatchType;
import com.gzc.just.play.last.war.centralserver.match.team.MatchTeam;

import java.util.List;
import java.util.Map;

/**
 * 匹配达成回调。
 *
 * 移植 C++ `CCSBattleMgr::OnBattleMached`（`CSBattleMgr.cpp:405`）：
 *
 * `@cpp
 * void CCSBattleMgr::OnBattleMached(EBattleMatchType type, UINT32 mapId,
 *                                   map<UINT32, vector<CCSMatchTeam*>>& teamList,
 *                                   map<UINT32, UINT32>* aiRobots);
 * `@
 *
 * 本 change 阶段 2~4 只定义该回调，真实实现（创建战斗 `CSToSS::CreateBattle`(16500)）在阶段 5。
 */
public interface BattleMatchedHandler {

    /**
     * @param matchType 匹配类型
     * @param mapId     地图 id
     * @param teamList  按阵营分组的队伍列表（C++ 的 `teamList`）
     * @param aiRobots  需要 AI 补位的座位：key = 座位号，value = 阵营 id（C++ 的 `aiRobots`）
     */
    void onBattleMatched(EBattleMatchType matchType, int mapId,
                         Map<Integer, List<MatchTeam>> teamList, Map<Integer, Integer> aiRobots);
}
