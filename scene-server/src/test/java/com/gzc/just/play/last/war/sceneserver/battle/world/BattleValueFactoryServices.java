package com.gzc.just.play.last.war.sceneserver.battle.world;

/**
 * 战斗内值对象构造能力夹具：静态入口改实例方法后供测试调用点复用。
 */
public final class BattleValueFactoryServices {

    /** 战斗内值对象构造 dao 实例，同时实现 BattleValueFactoryAccess 窄接口。 */
    public static final BattleValueFactoryDao DAO = new BattleValueFactoryDao();

    private BattleValueFactoryServices() {
    }
}
