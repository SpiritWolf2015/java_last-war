package com.gzc.just.play.last.war.sceneserver.util;

import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;

/** BattleMessageParserConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class BattleMessageParserConsts {

    public static final int CREATE_BATTLE = CSToSS.MsgId.eMsgToSSFromCS_CreateBattle_VALUE;

    private BattleMessageParserConsts() {
    }
}
