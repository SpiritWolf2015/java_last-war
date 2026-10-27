package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;

/**
 * battle 运行时上下文：统一承接随机源与战斗内 ID 序列。
 */
public class BattleRuntimeContext {

    private final long battleId;

    /** battle 内统一随机源（用于暴击/闪避/概率触发等）。 */
    private final Random rng;

    /** 记录 seed 便于日志与回放。 */
    private volatile long randomSeed;

    /** 召唤物 objguid 生成器（低 32 位使用高位标记避免与英雄 idx 冲突）。 */
    private final AtomicLong summonObjGuidSeq = new AtomicLong(0);

    /** 对齐 C++ battle->GetUniqueEffectID()：战斗内效果实例 ID 生成器。 */
    private final AtomicLong uniqueEffectIdSeq = new AtomicLong(0);

    public BattleRuntimeContext(long battleId) {
        this.battleId = battleId;
        long seed = System.currentTimeMillis() / 1000L;
        if (seed <= 0L) {
            seed = 1L;
        }
        this.randomSeed = seed;
        this.rng = new Random(seed);
    }

    public Random getRandom() {
        return rng;
    }

    public int nextRandomInt(int bound) {
        if (bound <= 0) {
            return 0;
        }
        return rng.nextInt(bound);
    }

    public long getRandomSeed() {
        return randomSeed;
    }

    public void setRandomSeed(long seed) {
        this.randomSeed = seed;
        this.rng.setSeed(seed);
    }

    public long nextSummonObjGuid() {
        long seq = summonObjGuidSeq.incrementAndGet();
        long low = 0x80000000L | (seq & 0x7fffffffL);
        return (battleId << 32) | (low & 0xffffffffL);
    }

    /**
     * 静态建筑 NPC 的 objguid（对齐 C++ `AddNPC`：`un32ObjIdx >= 1` 时直接把 objIdx 当 objGUID 用，
     * `SSBattle.cpp:1428-1432`）。
     *
     * <p>Java 侧额外保留 battleId 高位：`UnitRegistry#UNIT_TO_SESSION` 是进程级全局的
     * objguid→session 反查表（约 45 处调用：伤害/AI选敌/buff/技能结算都走它），
     * 若用裸 objIdx，多场同图战斗的基地 objIdx 相同会互相覆盖，导致跨战斗串台。
     * 低 32 位恒 < 2^31，与动态单位的 `0x80000000 | seq` 仍天然分离。
     *
     * <p>取 objIdx 一律走 {@link #staticObjIdxOf(long)}，不要直接用 `getObjectId()`。
     */
    public long nextStaticNpcObjGuid(int objIdx) {
        if (objIdx <= 0) {
            return 0L;
        }
        return (battleId << 32) | (objIdx & 0xffffffffL);
    }

    /**
     * 从静态建筑 objguid 还原配置里的 objIdx（C++ 侧 objGUID 与 objIdx 是同一个值）。
     */
    public static long staticObjIdxOf(long objGuid) {
        return objGuid & 0xffffffffL;
    }

    /**
     * 对外（下发客户端）的 objguid：静态建筑取配置 objIdx，其余单位原样。
     *
     * <p>客户端的建筑实体是按本地配置建的，GUID 恒等于 objIdx
     * （{@code JxBlGame.cs:286-289}）；GOAppear 等消息也是按 objguid 查实体决定是否新建
     * （{@code CGLCtrl_GameLogic_MsgHandler.cs:3142}）。下发带 battleId 高位的值会让客户端
     * 再建一份建筑（双模型 / 双血条），也会让 `BroadcastBuildingDestory` 之类按 GUID 查实体的
     * 消息查不到目标。因此所有往 proto 塞 objguid 的出口都走本方法。
     *
     * <p>注意：内部路由（如 `sendMsgToAllWatcher(objGuid, ...)` 的第一个参数）仍用内部 GUID。
     */
    public static long clientVisibleObjGuid(com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit unit) {
        if (unit == null) {
            return 0L;
        }
        if (unit.getObjectType() == com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType.BUILDING) {
            return staticObjIdxOf(unit.getObjectId());
        }
        return unit.getObjectId();
    }

    public long nextUniqueEffectId() {
        long seq = uniqueEffectIdSeq.incrementAndGet();
        return (battleId << 32) | (seq & 0xffffffffL);
    }
}
