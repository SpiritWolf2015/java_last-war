package com.gzc.just.play.last.war.sceneserver.gameobject.unit;

import java.util.Collections;
import java.util.List;

import lombok.Getter;
import lombok.Setter;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleCapabilityBundle;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;

/**
 * NPC类 - 非玩家控制的单位
 *
 * 对应C++ CSSNPC
 * 包括野怪、防御塔、建筑等NPC
 *
 * @author AI Assistant
 * @version 1.0.0
 * @since 2025-11-22
 */
@Getter
@Setter
public abstract class NPC extends GameUnit implements InBattlePojo {

    // NPC属性
    private int npcTypeId;              // NPC类型ID

    private String npcName;             // NPC名称

    /**
     * 对齐 C++ CSSNPC::m_n32BelongAltar / GetBelongAltar：
     * - 0 表示“非祭坛归属”
     * - >0 表示归属到某个祭坛（用于“祭坛兵”特殊规则）
     */
    private int belongAltar;

    /** 对齐 C++ `CSSNPC::m_n32BelongPoint`（野怪归属点）。 */
    private int belongPoint;

    /** 对齐 C++ `CSSNPC::m_WMBornPos`（野怪出生点）。 */
    private Position wmBornPos = new Position(0, 0, 0);

    /** 对齐 C++ `CSSNPC::SetOccupyPath`（占位巡逻路径）。 */
    private List<Position> occupyPath = Collections.emptyList();

    /** 对齐 C++ `m_bHeadIcoState`：祭坛建筑头顶是否存在“已放兵”图标。 */
    private boolean holdNpcHeadIconState;

    /** 对齐 C++ `m_SolderType`：祭坛建筑当前持有的小兵/怪物类型。 */
    private int holdNpcObjectType;

    /** 对齐 C++ `m_OwnGuiId`：触发该祭坛 icon 的拥有者 guid。 */
    private long holdNpcOwnerGuid;

    // AI相关

    private boolean hasAI;              // 是否拥有AI

    private int aiState;                // AI状态

    /**
     * 构造函数
     */
    public NPC(long objectId, int npcTypeId, String npcName, GameObjectCamp camp,
        int maxHealth, int maxMana, double attack, double defense, double speed) {
        this(objectId, npcTypeId, npcName, camp, maxHealth, maxMana, attack, defense, speed, null);
    }

    public NPC(long objectId, int npcTypeId, String npcName, GameObjectCamp camp,
        int maxHealth, int maxMana, double attack, double defense, double speed,
        BattleCapabilityBundle battleSession) {
        super(objectId, GameObjectType.NPC, camp, maxHealth, maxMana, attack, defense, speed,
            battleSession);

        this.npcTypeId = npcTypeId;
        this.npcName = npcName;
        this.hasAI = false;
        this.aiState = 0;
    }
}
