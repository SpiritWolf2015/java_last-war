package com.gzc.just.play.last.war.common.connection;

import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.gs.gstocs.GSToCS;

/** ServerConnectionConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class ServerConnectionConsts {

    /** 角色名取值（与构造入参 roleName 对应） */
    public static final String ROLE_SCENE = "scene";

    public static final String ROLE_CENTRAL = "central";

    public static final int HEARTBEAT_REQUEST_MSG_ID = GSToCS.MsgID.eMsgToCSFromGS_AskPing_VALUE;

    public static final int HEARTBEAT_RESPONSE_MSG_ID = CSToGS.MsgID.eMsgToGSFromCS_AskPingRet_VALUE;

    private ServerConnectionConsts() {
    }
}
