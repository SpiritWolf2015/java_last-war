package com.gzc.just.play.last.war.sceneserver.battle.service;

/** BattleServiceConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class BattleServiceConsts {

    /** 英雄绕泉水点散开的半径，对齐 C++ {@code bornMoveVec * 200}（SSBattle.cpp:358）。 */
    public static final double HERO_BORN_SCATTER_RADIUS = 200.0;

    /**
     * 英雄移动速度兜底：对齐 C++ {@code HeroCfg.xml} 的 {@code n32BaseMoveSpeed = 720}（世界单位/秒）。
     * 与 {@code BattleMoveConsts.DEFAULT_MOVE_SPEED} 同源。
     */
    public static final int DEFAULT_HERO_MOVE_SPEED = 720;

    /**
     * 英雄初始个人 CP：对齐 C++ {@code c_n32DefaultPerCp * 1000}（SSBattle.cpp:404，
     * {@code c_n32DefaultPerCp = 400} 见 CommonCPlus/Include/FBAll_Const.h:163）。
     * 客户端 {@code OnNetMsg_NotifyCurCP} 按 {@code /1000} 显示，即 400。
     */
    public static final int DEFAULT_PERSONAL_CP = 400 * 1000;

    private BattleServiceConsts() {
    }
}
