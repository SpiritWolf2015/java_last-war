package com.gzc.just.play.last.war.centralserver.config;

import java.util.ArrayList;
import java.util.List;

/**
 * 地图逻辑配置。
 *
 * 移植 C++ `SMapLogicCfg`（`CommonCPlus/Include/FBAll_Const.h:2166`）：
 *
 * `@cpp
 * struct SMapLogicCfg {
 *     UINT32 MapId;
 *     string MapName;
 *     UINT32 MapPic;
 *     UINT32 SeatCount;      // 最大玩家数
 *     vector<UINT32> PlayerModel;  // 玩家模式：3v3 2v4 1v5 5v5
 * };
 * `@
 *
 * C++ 的 `UINT32` 在此以 `int` 表示（实际取值远小于 2^31）；若将来出现超过
 * `Integer.MAX_VALUE` 的地图 id 需改为 `long`。
 */
public class SMapLogicCfg {

    private int mapId;

    private String mapName = "";

    private int mapPic;

    /** 最大玩家数（等于 PlayerModel 各项之和） */
    private int seatCount;

    /** 玩家模式：每队人数列表，如 3v3 为 [3, 3] */
    private List<Integer> playerModel = new ArrayList<>();

    public int getMapId() {
        return mapId;
    }

    public void setMapId(int mapId) {
        this.mapId = mapId;
    }

    public String getMapName() {
        return mapName;
    }

    public void setMapName(String mapName) {
        this.mapName = mapName;
    }

    public int getMapPic() {
        return mapPic;
    }

    public void setMapPic(int mapPic) {
        this.mapPic = mapPic;
    }

    public int getSeatCount() {
        return seatCount;
    }

    public void setSeatCount(int seatCount) {
        this.seatCount = seatCount;
    }

    public List<Integer> getPlayerModel() {
        return playerModel;
    }

    public void setPlayerModel(List<Integer> playerModel) {
        this.playerModel = playerModel;
    }
}
