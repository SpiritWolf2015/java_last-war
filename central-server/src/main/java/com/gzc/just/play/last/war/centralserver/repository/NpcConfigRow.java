package com.gzc.just.play.last.war.centralserver.repository;

import lombok.Getter;
import lombok.Setter;

import com.gzc.just.play.last.war.common.layer.process.ProcessPojo;

/**
 * npc_configs 表的行数据载体（原生 JDBC 映射用）。
 *
 * <p>贫血化 POJO：只持有列值，SQL 与 ResultSet 映射逻辑由 NpcConfigJdbcRepository 承担。
 */
@Getter
@Setter
public class NpcConfigRow implements ProcessPojo {

    /** 主键 npc_id。 */
    private long npcId;

    /** NPC 名称 npc_name。 */
    private String npcName;

    /** NPC 类型 npc_type。 */
    private int npcType;

    /** 等级 level。 */
    private int level;

    /** 生命 health。 */
    private int health;

    /** 攻击 attack。 */
    private int attack;

    /** 防御 defense。 */
    private int defense;

    /** 行为类型 behavior_type。 */
    private int behaviorType;

    /** AI 配置文本 ai_config。 */
    private String aiConfig;
}
