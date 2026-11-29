package com.gzc.just.play.last.war.sceneserver.connection;

import com.gzc.just.play.last.war.protobuf.cs.cstoss.CSToSS;
import com.gzc.just.play.last.war.protobuf.ss.sstocs.SSToCS;

/** SceneCfgSyncConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class SceneCfgSyncConsts {

    public static final int MSG_ASK_REGISTE = SSToCS.MsgID.eMsgToCSFromSS_AskRegiste_VALUE;

    public static final int MSG_ASK_ALL_CFG_LIST = SSToCS.MsgID.eMsgToCSFromSS_AskAllCfgList_VALUE;

    public static final int MSG_ASK_REGISTE_RET = CSToSS.MsgId.eMsgToSSFromCS_AskRegisteRet_VALUE;

    private SceneCfgSyncConsts() {
    }
}
