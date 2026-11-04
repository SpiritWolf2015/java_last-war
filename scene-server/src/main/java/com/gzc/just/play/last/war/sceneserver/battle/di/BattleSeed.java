package com.gzc.just.play.last.war.sceneserver.battle.di;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession.BattleMessageProcessor;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession.BattleOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession.BattleUnicastOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;

/**
 * 每场战斗的创建入参，作为 {@code BattleComponent} 的实例绑定传入对象图。
 *
 * <p>对齐 design D2：{@code battleId} / {@code battleName} / {@code miniBattleObjNum}
 * 与三个出站回调由工厂在每场战斗创建时一并绑定，战斗级对象从图中读取，
 * 不再由战斗根对象逐个接收 setter 注入。{@code battleType} 一并携带，
 * 用于图内判定引导战子类（对齐既有 {@code isGuideBattleRuntimeType} 分支）。
 *
 * <p>三个出站回调在部分测试与调用链里允许为 null，故此处不强制非空，
 * 由 {@code BattleSession} 侧的既有空值判断负责。
 */
public final class BattleSeed {

    private final long battleId;

    private final String battleName;

    private final long miniBattleObjNum;

    private final BattleInfo.BattleType battleType;

    private final BattleMessageProcessor battleMessageProcessor;

    private final BattleOutbound battleOutbound;

    private final BattleUnicastOutbound battleUnicastOutbound;

    /**
     * @param battleId 战斗 ID
     * @param battleName 战斗名称
     * @param miniBattleObjNum 动态单位 objguid 起点
     * @param battleType 战斗类型，用于引导战子类判定
     * @param battleMessageProcessor 战斗消息处理器，可为 null
     * @param battleOutbound 战斗广播出口，可为 null
     * @param battleUnicastOutbound 单播出口，可为 null
     */
    public BattleSeed(long battleId,
        String battleName,
        long miniBattleObjNum,
        BattleInfo.BattleType battleType,
        BattleMessageProcessor battleMessageProcessor,
        BattleOutbound battleOutbound,
        BattleUnicastOutbound battleUnicastOutbound) {
        this.battleId = battleId;
        this.battleName = battleName;
        this.miniBattleObjNum = miniBattleObjNum;
        this.battleType = battleType;
        this.battleMessageProcessor = battleMessageProcessor;
        this.battleOutbound = battleOutbound;
        this.battleUnicastOutbound = battleUnicastOutbound;
    }

    public long getBattleId() {
        return battleId;
    }

    public String getBattleName() {
        return battleName;
    }

    public long getMiniBattleObjNum() {
        return miniBattleObjNum;
    }

    public BattleInfo.BattleType getBattleType() {
        return battleType;
    }

    public BattleMessageProcessor getBattleMessageProcessor() {
        return battleMessageProcessor;
    }

    public BattleOutbound getBattleOutbound() {
        return battleOutbound;
    }

    public BattleUnicastOutbound getBattleUnicastOutbound() {
        return battleUnicastOutbound;
    }
}
