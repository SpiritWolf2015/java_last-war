package com.gzc.just.play.last.war.sceneserver.battle.model;

import lombok.Getter;
import lombok.Setter;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;

/**
 * 战斗运行态共享容器：承接战斗元数据、地图 ID 与 actor 时钟。
 *
 * <p>阶段 A 第四批：把 {@code BattleSession} 上可被窄接口观察到的运行态字段下沉到
 * 一个 per-battle 容器，使根对象与后续 L0 承载者持有同一实例，SHALL NOT 出现两份状态。
 * 容器由图提供（{@code @BattleScope}），同场复用、跨场隔离。
 *
 * <p>本类是纯状态载体：Lombok 生成访问器，源码零手写方法。
 * {@code creationTime} 在容器构造时固化，与「战斗对象图创建时刻」等价；
 * {@code currentBattleTimeMillis} 的 {@code Math.max(0L, ...)} 归一化仍由
 * {@code BattleSession} facade 在写入前完成，语义逐字不变。
 */
@Getter
@Setter
public class BattleRuntimeState implements InBattlePojo {

    /** 战斗信息（对齐 C++ CSSBattle 的战斗元数据），由建战流程注入。 */
    private BattleInfo battleInfo;

    /** battle 地图 ID（用于导航网格 / 机器人路径等按地图配置的逻辑）。 */
    private Integer mapId;

    /** 战斗创建时间（毫秒），用于超时判定与生命周期统计。 */
    private final long creationTime = System.currentTimeMillis();

    /** 战斗业务状态（对齐 C++ CSSBattle::SetBattleState）。 */
    private BattleState battleState = BattleState.SELECTING_HERO;

    /** 当前 battle actor tick 的权威时间，由生命周期协调器逐 tick 写入。 */
    private long currentBattleTimeMillis = 0L;
}
