package com.gzc.just.play.last.war.centralserver.service;

/** CentralMatchConsts 常量：由四层架构类迁出（规则 4.1.2 J1），值与 C++ 对齐注释逐字保留。 */
public final class CentralMatchConsts {

    /** 引导战建战请求消息 id（GCToCS.proto:42）。 */
    public static final int ASK_ID_GUIDE_BATTLE = 8240;

    /** 引导战 First（对齐 C++ eGuideMapType_First）。 */
    public static final int GUIDE_TYPE_FIRST = 1;

    /** 引导战 Second（对齐 C++ eGuideMapType_Second）。 */
    public static final int GUIDE_TYPE_SECOND = 2;

    /** CS 经 GS 下发客户端的转发消息 id（对齐 MatchmakingService）。 */
    public static final int MSG_ID_ORDER_POST_TO_GC = 24581;

    /** AI 机器人 guid 基数与昵称前缀，与 MatchmakingService 保持一致。 */
    public static final long AI_ROBOT_GUID_BASE = 900_000_000L;

    public static final String AI_ROBOT_NAME_PREFIX = "AI-";

    /** AskRet 错误码沿用 Java 既有小整数口径；与 C++ EFBAllErrorCode 负值逐一对齐留【待确认】。 */
    public static final int ERR_INVALID_GUIDE_TYPE = 5;

    public static final int ERR_INVALID_MAP_ID = 6;

    public static final int ERR_JUST_IN_BATTLE = 7;

    public static final int ERR_NULL_SCENE_SERVER = 8;

    public static final int ERR_NULL_USER = 4;

    public static final int DEFAULT_MAP_ID = 1002;

    private CentralMatchConsts() {
    }
}
