package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUserInfoWriteDao;

/**
 * 战斗中用户信息服务实例夹具：静态入口改实例方法后供测试调用点复用。
 */
public final class BattleUserInfoServices {

    /** 战斗中用户信息 pojo 的具名更新入口实例。 */
    public static final BattleUserInfoWriteDao DAO = new BattleUserInfoWriteDao();

    /** 战斗中用户信息服务实例，同时实现 BattleUserInfoAccess 窄接口。 */
    public static final BattleUserInfoService SERVICE = new BattleUserInfoService(DAO);

    private BattleUserInfoServices() {
    }
}
