package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.battle.world.BattleInfoWriteDao;

/**
 * 战斗信息服务实例夹具：静态入口改实例方法后供测试调用点复用。
 */
public final class BattleInfoServices {

    /** 战斗信息服务实例，同时实现 BattleInfoAccess 窄接口。 */
    public static final BattleInfoService SERVICE = new BattleInfoService(new BattleInfoWriteDao());

    private BattleInfoServices() {
    }
}
