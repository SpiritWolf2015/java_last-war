package com.gzc.just.play.last.war.sceneserver.battle.di;

import java.util.function.LongConsumer;
import java.util.function.LongFunction;

import lombok.Getter;

import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattlePojo;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleUnicastOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.SceneBattleType;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;

/**
 * 每场战斗的创建入参，作为 {@code BattleComponent} 的实例绑定传入对象图。
 *
 * <p>对齐 design D2：{@code battleId} / {@code battleName} / {@code miniBattleObjNum}
 * 与两个出站回调由工厂在每场战斗创建时一并绑定，战斗级对象从图中读取，
 * 不再由战斗根对象逐个接收 setter 注入。{@code battleType} 一并携带，
 * 用于图内判定引导战子类（对齐既有 {@code isGuideBattleRuntimeType} 分支）。
 *
 * <p>消息路由由 {@code BattleComponent.battleMessageRouter()} 提供，不再作为入参传入。
 *
 * <p>两个出站回调在部分测试与调用链里允许为 null，故此处不强制非空，
 * 由 {@code BattleSession} 侧的既有空值判断负责。
 *
 * <p>实现 {@link InBattlePojo}：本类是纯数据载体，不含业务逻辑，属 pojo 层。
 */
@Getter
public final class BattleSeed implements InBattlePojo {
    private final long battleId;
    private final String battleName;
    private final long miniBattleObjNum;

    private final SceneBattleType battleType;

    private final BattleOutbound battleOutbound;

    private final BattleUnicastOutbound battleUnicastOutbound;

    private final Integer mapId;

    private final BattleInfo battleInfo;

    private final long randomSeed;

    private final GridNavMap navMap;

    private final LongFunction<BattleUserInfo> playerBattleStatsProvider;

    private final LongConsumer heartbeatTickDelegate;

    /**
     * @param battleId 战斗 ID
     * @param battleName 战斗名称
     * @param miniBattleObjNum 动态单位 objguid 起点
     * @param battleType 战斗类型，用于引导战子类判定
     * @param battleOutbound 战斗广播出口，可为 null
     * @param battleUnicastOutbound 单播出口，可为 null
     */
    public BattleSeed(long battleId,
        String battleName,
        long miniBattleObjNum,
        SceneBattleType battleType,
        BattleOutbound battleOutbound,
        BattleUnicastOutbound battleUnicastOutbound) {
        this(battleId, battleName, miniBattleObjNum, battleType, battleOutbound,
            battleUnicastOutbound, null, null, 0L, null, null, null);
    }

    /**
     * 由建战工厂一次性绑定全部运行期入参，供图内初始化阶段读取，
     * SHALL NOT 再由 {@code BattleSessionRuntimeFactory} 经 setter 兜底透传。
     *
     * @param battleId 战斗 ID
     * @param battleName 战斗名称
     * @param miniBattleObjNum 动态单位 objguid 起点
     * @param battleType 战斗类型
     * @param battleOutbound 战斗广播出口，可为 null
     * @param battleUnicastOutbound 单播出口，可为 null
     * @param mapId 地图 ID
     * @param battleInfo 本场战斗元数据
     * @param randomSeed 战斗随机种子
     * @param navMap 导航网格
     * @param playerBattleStatsProvider 玩家战绩提供者
     * @param heartbeatTickDelegate 心跳阶段推进入口
     */
    public BattleSeed(long battleId,
        String battleName,
        long miniBattleObjNum,
        SceneBattleType battleType,
        BattleOutbound battleOutbound,
        BattleUnicastOutbound battleUnicastOutbound,
        Integer mapId,
        BattleInfo battleInfo,
        long randomSeed,
        GridNavMap navMap,
        LongFunction<BattleUserInfo> playerBattleStatsProvider,
        LongConsumer heartbeatTickDelegate) {
        this.battleId = battleId;
        this.battleName = battleName;
        this.miniBattleObjNum = miniBattleObjNum;
        this.battleType = battleType;
        this.battleOutbound = battleOutbound;
        this.battleUnicastOutbound = battleUnicastOutbound;
        this.mapId = mapId;
        this.battleInfo = battleInfo;
        this.randomSeed = randomSeed;
        this.navMap = navMap;
        this.playerBattleStatsProvider = playerBattleStatsProvider;
        this.heartbeatTickDelegate = heartbeatTickDelegate;
    }
}
