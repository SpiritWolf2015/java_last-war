package com.gzc.just.play.last.war.sceneserver.battle.manager;

import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;
import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleSeed;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleDao;

/**
 * battle 运行时上下文：统一承接随机源与战斗内 ID 序列。
 *
 * <p>对齐 C++ CSSBattle 的三个 ID 语义：
 * <ul>
 *   <li>动态单位 objguid：battle 内计数器递增，起点为配置常量 MiniBattleObjNum
 *       （SSBattle.h:455、SSBattle.cpp:45、SSKernelCfg.xml:16）；两场战斗的 objguid
 *       允许重复，单位表本来就是 per-battle 的</li>
 *   <li>静态建筑 objguid：直接用配置的 un32ObjIdx（SSBattle.cpp:1428-1432）</li>
 *   <li>效果实例 ID：另一个独立的 battle 内 INT32 计数器（SSBattle.cpp:866-870），
 *       与 objguid 互不相干</li>
 * </ul>
 *
 * <p>阶段 A 第五批：本类改由编译期图以 {@code @BattleScope} 提供，声明
 * {@link InBattleDao} 表达「战斗内状态仓储」层次；根对象与 L0 承载者 SHALL 持有
 * 同一实例，ID 序列与随机源 SHALL NOT 出现两份。
 */
@BattleScope
public class BattleRuntimeContext implements InBattleDao {

    private final long battleId;

    /** battle 内统一随机源（用于暴击/闪避/概率触发等）。 */
    private final Random rng;

    /** 记录 seed 便于日志与回放。 */
    private long randomSeed;

    /**
     * 动态单位 objguid 计数器，起点为 MiniBattleObjNum。
     *
     * <p>起点必须大于所有地图配置里出现过的静态 objIdx（当前三张图最大为 111），
     * 否则动态单位会与静态建筑撞号——C++ 现网取 60 只覆盖了 objIdx <= 26 的图，
     * 1000 图（objIdx 100~111）会撞号并在开战约 1~2 分钟后持续丢兵。
     */
    private final AtomicLong objectIdSeq;

    /** 对齐 C++ battle->GetUniqueEffectID()：战斗内效果实例 ID 生成器（独立于 objguid）。 */
    private final AtomicLong uniqueEffectIdSeq = new AtomicLong(0);

    /** 由图按本场入参构造，委托既有构造器以免改动运行期调用点。 */
    @Inject
    public BattleRuntimeContext(BattleSeed seed) {
        this(seed.getBattleId(), seed.getMiniBattleObjNum());
    }

    public BattleRuntimeContext(long battleId, long miniBattleObjNum) {
        this.battleId = battleId;
        this.objectIdSeq = new AtomicLong(miniBattleObjNum);
        long seed = System.currentTimeMillis() / 1000L;
        if (seed <= 0L) {
            seed = 1L;
        }
        this.randomSeed = seed;
        this.rng = new Random(seed);
    }

    public long getBattleId() {
        return battleId;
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

    /**
     * 动态单位（英雄 / 小兵 / 野怪 / 召唤物 / 祭坛兵）的 objguid：战斗内递增序号，
     * 首个返回值 = MiniBattleObjNum + 1。
     */
    public long nextSummonObjGuid() {
        return objectIdSeq.incrementAndGet();
    }

    /**
     * 静态建筑 NPC 的 objguid：就是地图配置的 objIdx（对齐 C++ AddNPC）。
     *
     * @return objIdx；objIdx <= 0 时返回 0（非法，调用方不应注册）
     */
    public long nextStaticNpcObjGuid(int objIdx) {
        return objIdx > 0 ? objIdx : 0L;
    }

    /**
     * 效果 / 弹道 / 被动技能实例的唯一 ID：战斗内独立 INT32 递增序号，
     * 到 Integer.MAX_VALUE 归零后继续（对齐 C++ GetUniqueEffectID）。
     */
    public int nextUniqueEffectId() {
        long seq = uniqueEffectIdSeq.incrementAndGet();
        if (seq >= Integer.MAX_VALUE) {
            uniqueEffectIdSeq.set(0L);
        }
        return (int) seq;
    }
}
