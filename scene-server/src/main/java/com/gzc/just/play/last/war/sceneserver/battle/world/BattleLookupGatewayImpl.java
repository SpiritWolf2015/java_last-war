package com.gzc.just.play.last.war.sceneserver.battle.world;

import java.util.Map;
import java.util.Random;
import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillMemory;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleSeed;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleController;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleRuntimeContext;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleRuntimeState;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.process.SkillManager;
import com.gzc.just.play.last.war.sceneserver.process.StatusEffectManager;

/**
 * 只读查询 / 身份 / 机器人技能态能力承载者：把 {@link BattleUnitLookup}、
 * {@link BattlePlayerLookup}、{@link BattleIdentityAccess}、
 * {@link BattleRobotSkillMemoryAccess} 共 18 个实现体从 {@code BattleSession} 迁出。
 *
 * <p>阶段 B 3.3d：承载者持有由编译期图提供、与根对象同一批的 L0 叶子对象
 * （{@code UnitRegistry} / {@code BattlePlayerRuntimeService} /
 * {@code BattleRuntimeState} / {@code BattleRuntimeContext} / {@code RobotSkillMemory}），
 * 方法体逐字保持抽取前语义（含 {@code isPlayerObserver} 的 {@code playerGuid > 0} 条件）。
 * 由 {@code BattleAssembler} 装配、不入编译期图（与 design D8 / D13 一致）。
 * {@link BattleConfigLookup} 的 10 个 getter 不在本批：其字段由测试 setter 注入，
 * 按 design D12 SHALL 保留在根对象。
 */
@BattleScope
public class BattleLookupGatewayImpl implements BattleUnitLookup, BattlePlayerLookup,
    BattleIdentityAccess, BattleRobotSkillMemoryAccess, InBattleController {

    /** 单位查询窄接口视图：由 {@code UnitRegistry} 实现，避免 controller 直接持有状态容器。 */
    private final BattleUnitLookup unitRegistry;

    private final BattlePlayerRuntimeService playerRuntimeService;

    private final BattleRuntimeState runtimeState;

    private final BattleRuntimeContext runtimeContext;

    private final RobotSkillMemory robotSkillMemory;

    private final long battleId;

    /**
     * 由装配器注入本场战斗唯一的 L0 叶子对象。
     *
     * @param unitRegistry 单位查询窄接口（由 {@code UnitRegistry} 实现）
     * @param playerRuntimeService 玩家运行态服务
     * @param runtimeState 运行态共享容器
     * @param runtimeContext 随机源与 ID 序列
     * @param robotSkillMemory 机器人技能态容器
     * @param battleId 战斗 ID
     */
    /** 由图按本场入参构造，委托既有构造器以免改动运行期调用点。 */
    @Inject
    public BattleLookupGatewayImpl(BattleUnitLookup unitRegistry,
        BattlePlayerRuntimeService playerRuntimeService, BattleRuntimeState runtimeState,
        BattleRuntimeContext runtimeContext, RobotSkillMemory robotSkillMemory, BattleSeed seed) {
        this(unitRegistry, playerRuntimeService, runtimeState, runtimeContext, robotSkillMemory,
            seed.getBattleId());
    }

    public BattleLookupGatewayImpl(BattleUnitLookup unitRegistry,
        BattlePlayerRuntimeService playerRuntimeService, BattleRuntimeState runtimeState,
        BattleRuntimeContext runtimeContext, RobotSkillMemory robotSkillMemory, long battleId) {
        this.unitRegistry = unitRegistry;
        this.playerRuntimeService = playerRuntimeService;
        this.runtimeState = runtimeState;
        this.runtimeContext = runtimeContext;
        this.robotSkillMemory = robotSkillMemory;
        this.battleId = battleId;
    }

    @Override
    public GameUnit getUnit(long objGuid) {
        return unitRegistry.getUnit(objGuid);
    }

    @Override
    public java.util.Collection<GameUnit> getAllUnits() {
        return unitRegistry.getAllUnits();
    }

    @Override
    public SkillManager getSkillManager(long objGuid) {
        return unitRegistry.getSkillManager(objGuid);
    }

    @Override
    public StatusEffectManager getStatusEffectManager(long objGuid) {
        return unitRegistry.getStatusEffectManager(objGuid);
    }

    @Override
    public Long getPlayerHeroObjGuid(long playerId) {
        return playerRuntimeService.getPlayerHeroObjGuid(playerId);
    }

    @Override
    public Long resolvePlayerGuidByHeroObjGuid(long heroObjGuid) {
        return playerRuntimeService.resolvePlayerGuidByHeroObjGuid(heroObjGuid);
    }

    @Override
    public boolean isPlayerObserver(long playerGuid) {
        return playerGuid > 0 && playerRuntimeService.isPlayerObserver(playerGuid);
    }

    @Override
    public Map<Long, Long> getPlayerToHeroObjGuidMap() {
        return playerRuntimeService.getPlayerRegistry().getPlayerToHeroObjGuidMap();
    }

    @Override
    public long getBattleId() {
        return battleId;
    }

    @Override
    public BattleInfo getBattleInfo() {
        return runtimeState.getBattleInfo();
    }

    @Override
    public Integer getMapId() {
        return runtimeState.getMapId();
    }

    @Override
    public long getCreationTime() {
        return runtimeState.getCreationTime();
    }

    @Override
    public long getCurrentBattleTimeMillis() {
        return runtimeState.getCurrentBattleTimeMillis();
    }

    @Override
    public Random getRandom() {
        return runtimeContext.getRandom();
    }

    @Override
    public int nextRandomInt(int bound) {
        return runtimeContext.nextRandomInt(bound);
    }

    @Override
    public long nextSummonObjGuid() {
        return runtimeContext.nextSummonObjGuid();
    }

    @Override
    public int nextUniqueEffectId() {
        return runtimeContext.nextUniqueEffectId();
    }

    @Override
    public RobotSkillMemory robotSkillMemoryStore() {
        return robotSkillMemory;
    }
}
