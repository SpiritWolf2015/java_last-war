package com.gzc.just.play.last.war.sceneserver.battle.entry;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleInfoServices;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoServices;

/**
 * 战斗阶段 -> 协议值（GSToGC.BattleStateChange.state）映射回归。
 *
 * 取值必须与客户端 e_BattleState（unity_lastwar/Assets/Scripts/GameDefine/GameDefine.cs:145-151）
 * 和 C++ eSSBS_*（cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.h:136-140）三方一致：
 * selecthero=0 / selectrune=1 / loading=2 / playing=3 / finish=4。
 *
 * 历史上 BattleService 里写死过 4/3/5/7，客户端 switch 无 case 命中，表现为加载进度条走完
 * 后停在加载界面不进战斗。这里把映射锁死，防止再次分叉。
 */
@DisplayName("BattleState：协议值映射")
class BattleStateProtoCodeTest {

    @Test
    @DisplayName("BattleState.getCode() SHALL 为 0/1/2/3/4")
    void battleStateCodesMatchClientEnum() {
        assertEquals(0, BattleState.SELECTING_HERO.getCode(), "eBS_SelectHero");
        assertEquals(1, BattleState.SELECTING_RUNE.getCode(), "eBS_SelectRune");
        assertEquals(2, BattleState.LOADING.getCode(), "eBS_Loading");
        assertEquals(3, BattleState.IN_PROGRESS.getCode(), "eBS_Playing");
        assertEquals(4, BattleState.FINISHED.getCode(), "eBS_Finished");
    }

    @Test
    @DisplayName("BattleReconnectAssembler.mapBattleState SHALL 委托 getCode()，不另写一份映射")
    void reconnectMappingUsesSameCodes() {
        BattleReconnectAssembler assembler = new BattleReconnectAssembler(BattleInfoServices.SERVICE,
            BattleUserInfoServices.SERVICE);
        for (BattleState state : BattleState.values()) {
            assertEquals(state.getCode(), assembler.mapBattleState(state),
                "mapBattleState 必须与 BattleState.getCode() 一致: " + state);
        }
        assertEquals(BattleState.SELECTING_HERO.getCode(), assembler.mapBattleState(null),
            "null 状态回退到 selecthero");
    }
}
