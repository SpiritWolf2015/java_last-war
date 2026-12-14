package com.gzc.just.play.last.war.sceneserver.battle.model;

import java.util.ArrayList;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 战斗记录（对应C++的SBattleResult）
 * 记录战斗的详细结果信息
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class BattleRecord implements InBattlePojo {

    // ==================== 战斗基本信息 ====================
    /** 战斗ID */
    private Long battleId;

    /** 战斗开始时间 */
    private Long startTime;

    /** 战斗结束时间 */
    private Long endTime;

    /** 战斗持续时间（秒） */
    private Long duration;

    /** 地图ID */
    private Integer mapId;

    /** 战斗类型 */
    private String battleType;

    // ==================== 获胜方信息 ====================
    /** 获胜队伍ID */
    private Integer winnerTeamId;

    /** 获胜队伍玩家列表 */
    private List<Long> winnerPlayerIds = new ArrayList<>();

    // ==================== 失败方信息 ====================
    /** 失败队伍ID */
    private Integer loserTeamId;

    /** 失败队伍玩家列表 */
    private List<Long> loserPlayerIds = new ArrayList<>();

    // ==================== 统计数据 ====================
    /** 总击杀数 */
    private Integer totalKills;

    /** 总死亡数 */
    private Integer totalDeaths;

    /** 总伤害值 */
    private Long totalDamage;

    /** 总治疗值 */
    private Long totalHealing;

    // ==================== 分数统计 ====================
    /** 获胜方总分 */
    private Integer winnerScore;

    /** 失败方总分 */
    private Integer loserScore;

    // ==================== 其他信息 ====================
    /** 是否已保存 */
    private Boolean saved;

    /** 备注 */
    private String remarks;
}
