package com.gzc.just.play.last.war.sceneserver.battle.entry;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUserInfoServices;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfig;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.config.UserHeroConfigManager;

/**
 * 地图默认英雄（对齐 C++ {@code GetUserHeroIdByMapId}）与真人未选英雄时的回退口径。
 */
@DisplayName("BattleHeroTypeAssigner：地图默认英雄回退")
class BattleHeroTypeAssignerMapDefaultTest {

    @Test
    @DisplayName("配置装载：mapId=1000 的默认英雄为 19999，未配置地图返回 0")
    void userHeroConfigLoadedFromXml() {
        UserHeroConfigManager cfg = new UserHeroConfigManager();
        assertEquals(19999, cfg.getUserHeroIdByMapId(1000), "对齐 C++ SS_userHero.xml：mapid=1000 -> 19999");
        assertEquals(0, cfg.getUserHeroIdByMapId(1001), "未配置地图返回 0（对齐 C++ GetUserHeroIdByMapId）");
        assertEquals(0, cfg.getUserHeroIdByMapId(null), "mapId 为空返回 0");
    }

    @Test
    @DisplayName("真人未选英雄且该英雄有单位配置时，使用地图默认英雄")
    void realPlayerWithoutChoiceUsesMapDefaultHero() {
        UnitConfigManager unitConfig = new UnitConfigManager();
        unitConfig.registerHeroConfig(19999, new UnitConfig());
        UserHeroConfigManager userHero = new UserHeroConfigManager();
        BattleHeroTypeAssigner assigner = new BattleHeroTypeAssigner(unitConfig, userHero,
            BattleUserInfoServices.SERVICE);

        List<BattleUserInfo> users = new ArrayList<>();
        BattleUserInfo real = new BattleUserInfo();
        real.setUserId(1L);
        BattleUserInfoServices.SERVICE.setIsAI(real, false);
        users.add(real);

        int[] result = assigner.assign(20261026L, users, 1000);
        assertEquals(19999, result[0]);
    }

    @Test
    @DisplayName("地图默认英雄没有单位配置时回退机器人池，不把建不出的英雄发出去")
    void mapDefaultHeroWithoutUnitConfigFallsBackToPool() {
        UnitConfigManager unitConfig = new UnitConfigManager();
        UserHeroConfigManager userHero = new UserHeroConfigManager();
        BattleHeroTypeAssigner assigner = new BattleHeroTypeAssigner(unitConfig, userHero,
            BattleUserInfoServices.SERVICE);

        List<BattleUserInfo> users = new ArrayList<>();
        BattleUserInfo real = new BattleUserInfo();
        real.setUserId(2L);
        BattleUserInfoServices.SERVICE.setIsAI(real, false);
        users.add(real);

        int[] result = assigner.assign(20261026L, users, 1000);
        assertEquals(BattleEntryConsts.DEFAULT_HERO_TYPE_ID, result[0], "池为空时回退兜底常量");
    }

    @Test
    @DisplayName("机器人座位不占用地图默认英雄（C++ 机器人走 RandomPickHero）")
    void aiSeatDoesNotUseMapDefaultHero() {
        UnitConfigManager unitConfig = new UnitConfigManager();
        unitConfig.registerHeroConfig(19999, new UnitConfig());
        UserHeroConfigManager userHero = new UserHeroConfigManager();
        BattleHeroTypeAssigner assigner = new BattleHeroTypeAssigner(unitConfig, userHero,
            BattleUserInfoServices.SERVICE);

        List<BattleUserInfo> users = new ArrayList<>();
        BattleUserInfo ai = new BattleUserInfo();
        ai.setUserId(3L);
        BattleUserInfoServices.SERVICE.setIsAI(ai, true);
        users.add(ai);

        int[] result = assigner.assign(20261026L, users, 1000);
        assertEquals(BattleEntryConsts.DEFAULT_HERO_TYPE_ID, result[0], "机器人不走地图默认英雄分支");
    }
}
