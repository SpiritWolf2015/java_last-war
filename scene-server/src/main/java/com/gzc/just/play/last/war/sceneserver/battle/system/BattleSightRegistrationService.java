package com.gzc.just.play.last.war.sceneserver.battle.system;

import java.util.Map;
import javax.inject.Inject;

import com.gzc.just.play.last.war.sceneserver.battle.di.BattleScope;
import com.gzc.just.play.last.war.sceneserver.battle.layer.InBattleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerRuntimeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitLookup;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;

/**
 * 视野注册能力承载者：从 {@code BattleSession} 迁出 2 个视野注册业务方法。
 *
 * <p>对齐 C++ {@code CSSBattle::AddISSUserToSight} / {@code UserReconnectToBattleSS}：
 * 取玩家英雄阵营后注册到视野系统。依赖玩家运行态、单位只读查询与视野系统，
 * 不反向依赖战斗根对象。
 */
@BattleScope
public class BattleSightRegistrationService implements InBattleService {

    private final BattlePlayerRuntimeService playerRuntimeService;

    private final BattleUnitLookup unitLookup;

    private final SightSystem sightSystem;

    /**
     * 构造承载者。
     *
     * @param playerRuntimeService 玩家运行态服务
     * @param unitLookup 单位只读查询
     * @param sightSystem 视野系统
     */
    @Inject
    public BattleSightRegistrationService(BattlePlayerRuntimeService playerRuntimeService,
        BattleUnitLookup unitLookup, SightSystem sightSystem) {
        this.playerRuntimeService = playerRuntimeService;
        this.unitLookup = unitLookup;
        this.sightSystem = sightSystem;
    }

    /** 进入战斗时注册全部玩家到视野（非 OB 观众）。 */
    public void addAllPlayersToSight() {
        Map<Long, Long> playerToHeroObjGuidMap =
            playerRuntimeService.getPlayerRegistry().getPlayerToHeroObjGuidMap();
        for (Map.Entry<Long, Long> entry : playerToHeroObjGuidMap.entrySet()) {
            Long playerGuid = entry.getKey();
            if (playerGuid == null || playerGuid <= 0) {
                continue;
            }
            Long heroObjGuid = entry.getValue();
            if (heroObjGuid == null || heroObjGuid <= 0) {
                continue;
            }
            GameUnit unit = unitLookup.getUnit(heroObjGuid);
            if (unit == null) {
                continue;
            }
            GameObjectCamp camp = unit.getCamp();
            if (camp == null) {
                continue;
            }
            sightSystem.addUserToSight(playerGuid, camp, false);
        }
    }

    /** 玩家重连时注册到视野（对齐 C++ UserReconnectToBattleSS）。 */
    public void addUserToSightForReconnect(long playerGuid) {
        if (playerGuid <= 0) {
            return;
        }
        Long heroObjGuid = playerRuntimeService.getPlayerHeroObjGuid(playerGuid);
        if (heroObjGuid == null || heroObjGuid <= 0) {
            return;
        }
        GameUnit unit = unitLookup.getUnit(heroObjGuid);
        if (unit == null) {
            return;
        }
        GameObjectCamp camp = unit.getCamp();
        if (camp == null) {
            return;
        }
        sightSystem.addUserToSight(playerGuid, camp, false);
    }
}
