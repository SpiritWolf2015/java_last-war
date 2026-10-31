package com.gzc.just.play.last.war.centralserver.match.list;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.config.MatchAiFillWaitConfig;
import com.gzc.just.play.last.war.centralserver.config.SMapLogicCfg;
import com.gzc.just.play.last.war.centralserver.match.team.MatchTeam;

/**
 * 普通对战匹配列表。
 *
 * 移植 C++ `CCSMatchList_Nomal`（`BattleMatcher/CMatchList_Nomal.h` 与
 * `src/CMatchList_Nomal.cpp`）：管理多个匹配房间，队伍优先加入已有房间，
 * 都放不下时新建房间。
 *
 * 未移植：`AddInvitePlayer` —— C++ 中邀请推送 `NotifyOneMatchNeedOne`(230) 所在分支
 * 已被 `if (false && ...)` 屏蔽，没有触发路径。
 */
public class MatchListNomal implements IMatchList {

    private static final Logger LOGGER = LoggerFactory.getLogger(MatchListNomal.class);

    private final SMapLogicCfg mapLogicCfg;

    /** 新建房间时透传的 AI 补位等待区间（秒） */
    private final int aiFillWaitMinSeconds;

    private final int aiFillWaitMaxSeconds;

    private final Map<Integer, MatchRoomNomal> roomList = new LinkedHashMap<>();

    private BattleMatchedHandler matchedHandler;

    public MatchListNomal(SMapLogicCfg mapLogicCfg) {
        this(mapLogicCfg, MatchAiFillWaitConfig.DEFAULT_MIN_SECONDS, MatchAiFillWaitConfig.DEFAULT_MAX_SECONDS);
    }

    public MatchListNomal(SMapLogicCfg mapLogicCfg, int aiFillWaitMinSeconds, int aiFillWaitMaxSeconds) {
        if (mapLogicCfg == null || mapLogicCfg.getPlayerModel().isEmpty()) {
            throw new IllegalArgumentException("MapLogicCfg with PlayerModel is required");
        }
        this.mapLogicCfg = mapLogicCfg;
        this.aiFillWaitMinSeconds = aiFillWaitMinSeconds;
        this.aiFillWaitMaxSeconds = aiFillWaitMaxSeconds;
    }

    public void setMatchedHandler(BattleMatchedHandler matchedHandler) {
        this.matchedHandler = matchedHandler;
    }

    @Override
    public SMapLogicCfg getMapLogicCfg() {
        return mapLogicCfg;
    }

    public Map<Integer, MatchRoomNomal> getRoomList() {
        return roomList;
    }

    /** 移植 `CCSMatchList_Nomal::AddOneTeam` */
    @Override
    public boolean addOneTeam(MatchTeam team) {
        for (MatchRoomNomal room : roomList.values()) {
            if (room.addOneTeam(team)) {
                return true;
            }
        }
        MatchRoomNomal room = new MatchRoomNomal(mapLogicCfg, aiFillWaitMinSeconds, aiFillWaitMaxSeconds);
        room.setMatchedHandler(matchedHandler);
        room.addOneTeam(team);
        roomList.put(room.getRoomId(), room);
        LOGGER.debug("[MatchListNomal] created roomId={} mapId={}", room.getRoomId(), mapLogicCfg.getMapId());
        return true;
    }

    /** 移植 `CCSMatchList_Nomal::RemoveOneTeam` */
    @Override
    public boolean removeOneTeam(MatchTeam team) {
        for (MatchRoomNomal room : roomList.values()) {
            if (room.removeOneTeam(team)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 移植 `CCSMatchList_Nomal::Update`：房间 Update 返回 true 表示该房间已结束，随即销毁。
     */
    @Override
    public void update() {
        List<Integer> finished = new ArrayList<>();
        for (Map.Entry<Integer, MatchRoomNomal> entry : roomList.entrySet()) {
            if (entry.getValue().update()) {
                finished.add(entry.getKey());
            }
        }
        for (Integer roomId : finished) {
            roomList.remove(roomId);
            LOGGER.debug("[MatchListNomal] roomId={} finished and removed", roomId);
        }
    }
}
