package com.gzc.just.play.last.war.sceneserver.battle.system;

import com.gzc.just.play.last.war.sceneserver.battle.world.HeroWriteDao;

/**
 * 英雄业务服务实例夹具：静态入口改实例方法后供测试调用点复用。
 */
public final class HeroServices {

    /** 英雄状态具名更新入口实例。 */
    public static final HeroWriteDao DAO = new HeroWriteDao();

    /** 英雄业务服务实例，同时实现 HeroServiceAccess 窄接口。 */
    public static final HeroService SERVICE = new HeroService(DAO);

    private HeroServices() {
    }
}
