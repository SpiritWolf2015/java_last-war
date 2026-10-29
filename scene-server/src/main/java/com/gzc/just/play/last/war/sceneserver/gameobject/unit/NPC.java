package com.gzc.just.play.last.war.sceneserver.gameobject.unit;

import com.gzc.just.play.last.war.sceneserver.ai.AIController;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.move.astar.WorldPoint;
import org.slf4j.Logger;

import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;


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
public abstract class NPC extends GameUnit {

    public enum NpcAiKind {
        DEFAULT,
        SOLDIER,
        WILD,
        BUILDING
    }

    private static final Logger log = LoggerFactory.getLogger(NPC.class);

    private static final long serialVersionUID = 1L;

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

    // Getter和Setter方法


    public int getNpcTypeId() {
        return npcTypeId;
    }

    public void setNpcTypeId(int npcTypeId) {
        this.npcTypeId = npcTypeId;
    }

    public String getNpcName() {
        return npcName;
    }

    public void setNpcName(String npcName) {
        this.npcName = npcName;
    }

    public int getBelongAltar() {
        return belongAltar;
    }

    public void setBelongAltar(int belongAltar) {
        this.belongAltar = belongAltar;
    }

    public int getBelongPoint() {
        return belongPoint;
    }

    public void setBelongPoint(int belongPoint) {
        this.belongPoint = belongPoint;
    }

    public Position getWmBornPos() {
        Position p = this.wmBornPos;
        return p == null ? new Position(0, 0, 0) : new Position(p.getX(), p.getY(), p.getZ());
    }

    public void setWmBornPos(Position wmBornPos) {
        if (wmBornPos == null) {
            this.wmBornPos = new Position(0, 0, 0);
            return;
        }
        this.wmBornPos = new Position(wmBornPos.getX(), wmBornPos.getY(), wmBornPos.getZ());
    }

    public List<Position> getOccupyPath() {
        if (occupyPath == null || occupyPath.isEmpty()) {
            return Collections.emptyList();
        }
        List<Position> copy = new ArrayList<>(occupyPath.size());
        for (Position p : occupyPath) {
            if (p == null) {
                continue;
            }
            copy.add(new Position(p.getX(), p.getY(), p.getZ()));
        }
        return Collections.unmodifiableList(copy);
    }

    public void setOccupyPath(List<Position> path) {
        if (path == null || path.isEmpty()) {
            this.occupyPath = Collections.emptyList();
            return;
        }
        List<Position> copy = new ArrayList<>(path.size());
        for (Position p : path) {
            if (p == null) {
                continue;
            }
            copy.add(new Position(p.getX(), p.getY(), p.getZ()));
        }
        this.occupyPath = copy.isEmpty() ? Collections.emptyList() : Collections.unmodifiableList(copy);
    }

    /**
     * 对齐 C++ `SetHoldNPCState`：记录祭坛建筑当前头顶 icon 状态。
     */
    public void setHoldNpcState(boolean enabled, int objectType, long ownerGuid) {
        if (!enabled || objectType <= 0 || ownerGuid <= 0) {
            clearHoldNpcState();
            return;
        }
        this.holdNpcHeadIconState = true;
        this.holdNpcObjectType = objectType;
        this.holdNpcOwnerGuid = ownerGuid;
    }

    public void clearHoldNpcState() {
        this.holdNpcHeadIconState = false;
        this.holdNpcObjectType = 0;
        this.holdNpcOwnerGuid = 0L;
    }

    public boolean hasHoldNpcState() {
        return holdNpcHeadIconState && holdNpcObjectType > 0 && holdNpcOwnerGuid > 0;
    }

    public int getHoldNpcObjectType() {
        return holdNpcObjectType;
    }

    public long getHoldNpcOwnerGuid() {
        return holdNpcOwnerGuid;
    }

    /**
     * 取本 NPC 类型配置。
     * unitConfig 是进程级单例（Spring bean），经由 BattleSession 持有；
     * 未挂载到 session 时（单测/离线构造）返回 null，调用方按“无配置”处理。
     */
    private UnitConfigManager.UnitConfig resolveNpcTypeConfig() {
        BattleSession session = BattleSession.getSessionByUnitId(getObjectId());
        if (session == null || session.getUnitConfig() == null) {
            return null;
        }
        return session.getUnitConfig().getNpcConfigByTypeId(npcTypeId);
    }

    /**
     * 对齐 C++ `CheckGUnitNPCICO`：仅祭坛建筑才允许补发头顶 icon。
     */
    public boolean isAltarBuildingForIcon() {
        if (getObjectType() != GameObjectType.BUILDING) {
            return false;
        }
        UnitConfigManager.UnitConfig cfg = resolveNpcTypeConfig();
        return cfg != null
                && cfg.npcCate == UnitConfigManager.NPC_CATE_BUILDING
                && cfg.npcCateChild == UnitConfigManager.NPC_CATE_CHILD_ALTAR;
    }

    /**
     * 对齐 C++ `IfNPC_Building() && eNPCCateChild == eNPCChild_BUILD_Base`：本 NPC 是不是基地建筑。
     *
     * <p>推基地结束战斗的判定链第一环（`SSBattle_Func.cpp:316`）。两点与 Java 现状的差异：
     * <ul>
     *   <li>C++ `IfNPC_Building()` 判的是配置里的 `eNPCCate == eNPCCate_Building(3)`，
     *       不是 Java 的 `GameObjectType`；Java 的静态建筑 NPC 构造时 objectType 是 NPC，
     *       按 objectType 判会恒为 false，所以这里只看 npcCate。</li>
     *   <li>子类型这一层不能省：商店（21002，child=12）的 npcCate 也是 3。</li>
     * </ul>
     *
     * <p>注：{@link #isAltarBuildingForIcon()} 额外判了 `objectType == BUILDING`。静态建筑注册时
     * `UnitConfigManager#applyTo`（:393-395）会按 npcCate 把 objectType 置为 BUILDING，因此它在
     * 真实链路上是有效的（`AltarBornSoldierSpawnTest` 即为证）；这里不重复该层判定，只为与
     * C++ `IfNPC_Building()`（只看 npcCate）保持一致。
     */
    public boolean isBaseBuilding() {
        UnitConfigManager.UnitConfig cfg = resolveNpcTypeConfig();
        return cfg != null
                && cfg.npcCate == UnitConfigManager.NPC_CATE_BUILDING
                && cfg.npcCateChild == UnitConfigManager.NPC_CATE_CHILD_BASE;
    }

    /**
     * 按占位路径启动一次移动（对齐 C++ `SetOccupyPath` 的最小可运行行为）。
     */

    public void applyOccupyPathMoveIfNeeded() {
        if (occupyPath == null || occupyPath.isEmpty()) {
            return;
        }
        List<WorldPoint> waypoints = new ArrayList<>(occupyPath.size());
        for (Position p : occupyPath) {
            if (p == null) {
                continue;
            }
            waypoints.add(new WorldPoint(p.getX(), p.getZ()));
        }
        if (waypoints.isEmpty()) {
            return;
        }
        WorldPoint target = waypoints.get(waypoints.size() - 1);
        moveToPositionWithPath(waypoints, target.x(), target.z(), Math.max(0.1, getMoveSpeed()));
    }
    
    // AI相关

    private boolean hasAI;              // 是否拥有AI
    private int aiState;                // AI状态
    
    // 掉落相关
    private int dropGoldMin;            // 掉落金币最小值
    private int dropGoldMax;            // 掉落金币最大值
    private int dropExpMin;             // 掉落经验最小值
    private int dropExpMax;             // 掉落经验最大值

    /**
     * 构造函数
     */
    public NPC(long objectId, int npcTypeId, String npcName, GameObjectCamp camp,
               int maxHealth, int maxMana, double attack, double defense, double speed) {
        this(objectId, npcTypeId, npcName, camp, maxHealth, maxMana, attack, defense, speed, null);
    }

    public NPC(long objectId, int npcTypeId, String npcName, GameObjectCamp camp,
               int maxHealth, int maxMana, double attack, double defense, double speed,
               BattleSession battleSession) {
        super(objectId, GameObjectType.NPC, camp, maxHealth, maxMana, attack, defense, speed,
                battleSession);
        
        this.npcTypeId = npcTypeId;
        this.npcName = npcName;
        this.hasAI = false;
        this.aiState = 0;
        
        this.dropGoldMin = 0;
        this.dropGoldMax = 0;
        this.dropExpMin = 0;
        this.dropExpMax = 0;
    }

    /**
     * 初始化NPC
     */
    @Override
    public void initialize() {
        super.initialize();
        log.info("Initialized NPC: npcId={}, npcName={}, camp={}", npcTypeId, npcName, getCamp());
    }

    /**
     * 销毁NPC
     */
    @Override
    public void destroy() {
        log.info("Destroyed NPC: npcId={}, npcName={}", npcTypeId, npcName);
        super.destroy();
    }
    
    /**
     * 获取是否拥有AI
     */
    public boolean isHasAI() {
        return hasAI;
    }
    
    /**
     * 获取AI状态
     */
    public int getAiState() {
        return aiState;
    }
    
    /**
     * 设置AI状态
     */
    public void setAiState(int aiState) {
        this.aiState = aiState;
    }
    
    /**
     * 获取掉落金币最小值
     */
    public int getDropGoldMin() {
        return dropGoldMin;
    }
    
    /**
     * 设置掉落金币最小值
     */
    public void setDropGoldMin(int dropGoldMin) {
        this.dropGoldMin = dropGoldMin;
    }
    
    /**
     * 获取掉落金币最大值
     */
    public int getDropGoldMax() {
        return dropGoldMax;
    }
    
    /**
     * 设置掉落金币最大值
     */
    public void setDropGoldMax(int dropGoldMax) {
        this.dropGoldMax = dropGoldMax;
    }
    
    /**
     * 获取掉落经验最小值
     */
    public int getDropExpMin() {
        return dropExpMin;
    }
    
    /**
     * 设置掉落经验最小值
     */
    public void setDropExpMin(int dropExpMin) {
        this.dropExpMin = dropExpMin;
    }
    
    /**
     * 获取掉落经验最大值
     */
    public int getDropExpMax() {
        return dropExpMax;
    }
    
    /**
     * 设置掉落经验最大值
     */
    public void setDropExpMax(int dropExpMax) {
        this.dropExpMax = dropExpMax;
    }

    /**
     * 处理心跳（对齐 C++ CSSNPC::OnHeartBeat()）
     * <p>C++ 逻辑：检查生命周期 → 调用 m_pAI->HeartBeat()
     * <p>Java 实现：调用父类逻辑 → 调用 aiController.heartBeat()（对应 C++ 的 m_pAI->HeartBeat()）
     */
    @Override
    public void onHeartBeat(long currentTime, long deltaTime) {
        if (!isAlive()) {
            return;
        }

        // 1. 调用父类逻辑（恢复、移动、死亡检查）
        super.onHeartBeat(currentTime, deltaTime);
        
        // 2. 对齐 C++：调用 AI 心跳（m_pAI->HeartBeat()）
        // 对应 C++ CSSNPC::OnHeartBeat() 中的 m_pAI->HeartBeat(t, span)
        AIController ai = getAiController();
        if (ai != null) {
            try {
                int tickSpan = (deltaTime > Integer.MAX_VALUE) ? Integer.MAX_VALUE : (int) Math.max(0, deltaTime);
                ai.heartBeat(currentTime, tickSpan);
            } catch (Exception e) {
                log.debug("NPC AIController heartbeat failed: unit={}", getObjectId(), e);
            }
        }
    }

    /**
     * 检查死亡状态
     */
    @Override
    protected void checkDeadState() {
        if (getCurrentHealth() <= 0 && !isDead()) {
            die();
            onDeath();
        }
    }

    /**
     * NPC死亡时的特殊处理
     */
    protected void onDeath() {
        log.info("NPC {} died: npcId={}, npcName={}", getObjectId(), npcTypeId, npcName);
    }

    /**
     * 获取掉落的金币
     */
    public int getDropGold() {
        if (dropGoldMin >= dropGoldMax) {
            return dropGoldMin;
        }
        int range = dropGoldMax - dropGoldMin;
        com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession session =
                com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession.getSessionByUnitId(getObjectId());
        java.util.Random rng = (session != null) ? session.getRandom() : java.util.concurrent.ThreadLocalRandom.current();
        return dropGoldMin + rng.nextInt(range);

    }

    /**
     * 获取掉落的经验
     */
    public int getDropExp() {
        if (dropExpMin >= dropExpMax) {
            return dropExpMin;
        }
        int range = dropExpMax - dropExpMin;
        com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession session =
                com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession.getSessionByUnitId(getObjectId());
        java.util.Random rng = (session != null) ? session.getRandom() : java.util.concurrent.ThreadLocalRandom.current();
        return dropExpMin + rng.nextInt(range);

    }

    /**
     * 设置掉落金币范围
     */
    public void setDropGoldRange(int min, int max) {
        this.dropGoldMin = min;
        this.dropGoldMax = Math.max(min, max);
    }

    /**
     * 设置掉落经验范围
     */
    public void setDropExpRange(int min, int max) {
        this.dropExpMin = min;
        this.dropExpMax = Math.max(min, max);
    }

    /**
     * 解析当前 NPC 的 AI 分型：对齐 C++ `CSSNPC::LoadNPCCfg/IfSolider` 主干。
     */
    public NpcAiKind resolveAiKind() {
        if (getObjectType() == GameObjectType.BUILDING) {
            return NpcAiKind.BUILDING;
        }
        if (getObjectType() == GameObjectType.SOLDIER) {
            return NpcAiKind.SOLDIER;
        }
        if (getObjectType() == GameObjectType.MONSTER && belongAltar <= 0) {
            return NpcAiKind.WILD;
        }

        UnitConfigManager.UnitConfig cfg = resolveNpcTypeConfig();
        if (cfg != null) {
            if (cfg.npcCate == 3) {
                return NpcAiKind.BUILDING;
            }
            if (cfg.npcCate == 2) {
                return NpcAiKind.SOLDIER;
            }
            if (cfg.npcCate == 1) {
                return belongAltar > 0 ? NpcAiKind.SOLDIER : NpcAiKind.WILD;
            }
        }

        if (belongAltar > 0) {
            return NpcAiKind.SOLDIER;
        }
        if (getObjectType() == GameObjectType.MONSTER) {
            return NpcAiKind.WILD;
        }
        return NpcAiKind.DEFAULT;
    }

    /**
     * 是否为NPC
     */
    @Override
    public boolean isNPC() {
        return true;
    }

    /**
     * 对齐 C++ `IfSolider()`：普通 Soldier 与“祭坛归属野怪”都按 Soldier 语义处理。
     */
    @Override
    public boolean isSoldier() {
        return resolveAiKind() == NpcAiKind.SOLDIER;
    }

    /**
     * 启用AI
     */

    public void enableAI() {
        this.hasAI = true;
        log.info("NPC {} AI enabled", getObjectId());
    }

    /**
     * 禁用AI
     */
    public void disableAI() {
        this.hasAI = false;
        log.info("NPC {} AI disabled", getObjectId());
    }

    @Override
    public String toString() {
        return String.format("NPC{id=%d, npcId=%d, npcName=%s, camp=%s, hp=%d/%d, hasAI=%b, alive=%b}",
                getObjectId(), npcTypeId, npcName, getCamp(), 
                getCurrentHealth(), getMaxHealth(), hasAI, !isDead());
    }
}
