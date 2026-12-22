package com.gzc.just.play.last.war.centralserver.service;

/** GuideProgressConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class GuideProgressConsts {

    /** C++ GUIDE_SIGN（CSUserDBDataStruct.h:333）。 */
    public static final String GUIDE_SIGN = ",";

    /** C++ 引导结束标记（CSUserDBDataStruct.h:336）。 */
    public static final String GUIDE_END_MARK = "ok";

    /** GC 登录请求消息 id（GCToCS.proto）。 */
    public static final int ASK_ID_LOGIN = 8193;

    /** GSToGC.GuideCSStepInfo 消息 id（GSToGC.proto:165）。 */
    public static final int MSG_ID_GUIDE_RESP = 300;

    /** CS 经 GS 下发客户端的转发消息 id，与 CentralMatchConsts 保持一致。 */
    public static final int MSG_ID_ORDER_POST_TO_GC = 24581;

    /** 顶号禁止错误码沿用 Java 既有小整数口径；与 C++ EFBAllErrorCode 负值逐一对齐留【待确认】。 */
    public static final int ERR_GUIDE_USER_FORBIT = 9;

    /** GCToCS.GuideCSStepComp 消息 id（GCToCS.proto:44）。 */
    public static final int MSG_ID_COMP_CS_GUIDE_STEP = 8242;

    /** SSToCS.UpGuideBattleStep 消息 id（SSToCS.proto:47）。 */
    public static final int MSG_ID_UPDATE_GUIDE_BATTLE_STEP = 8231;

    /** 引导战建战请求消息 id，C++ 步骤完成回包的 askid 逐字照抄 8240。 */
    public static final int ASK_ID_GUIDE_BATTLE = 8240;

    /** 已存在引导任务错误码沿用 Java 小整数口径；与 C++ EFBAllErrorCode 负值逐一对齐留【待确认】。 */
    public static final int ERR_EXIST_GUIDE_TASK_ID = 10;

    /** SSToCS.AskUserGoHall 消息 id（SSToCS.proto:37）。 */
    public static final int MSG_ID_ASK_USER_GO_HALL = 8226;

    /**
     * C++ / Unity GSToGC.BattleState::finish 线格式数值（GSToGC.proto:889）；
     * Java proto 的 finish 枚举值（=4）SHALL NOT 用于 8226 消费侧。
     */
    public static final int BATTLE_STATE_FINISH_VALUE = 5;

    /** C++ / Unity GSToGC.BattleState::waiting 线格式数值（GSToGC.proto:885）；Java proto 无 waiting 枚举。 */
    public static final int BATTLE_STATE_WAITING_VALUE = 1;

    public static final String SQL_COUNT_GUIDE_ROW = "SELECT COUNT(*) FROM gameuser_guide WHERE obj_id = ?";

    public static final String SQL_INSERT_GUIDE_ROW = "INSERT INTO gameuser_guide (obj_id) VALUES (?)";

    public static final String SQL_SELECT_GUIDE_STEPS =
        "SELECT obj_cs_guide_com_steps FROM gameuser_guide WHERE obj_id = ?";

    public static final String SQL_UPDATE_GUIDE_STEPS =
        "UPDATE gameuser_guide SET obj_cs_guide_com_steps = ? WHERE obj_id = ?";

    private GuideProgressConsts() {
    }
}
