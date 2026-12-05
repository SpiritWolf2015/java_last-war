package com.gzc.just.play.last.war.centralserver.user;

/** 创角与改名常量：对齐 C++ FBAll_Const.h / CSUserMgr_GCMsg.cpp 的实测值。 */
public final class UserProfileConsts {

    /** C++ c_n32DefaultNickNameLen = 32（FBAll_Const.h:45）。 */
    public static final int DEFAULT_NICK_NAME_LEN = 32;

    /** C++ OnMsgFromGC_AskChangeNickname 的最小长度（CSUserMgr_GCMsg.cpp:602）。 */
    public static final int CHANGE_NICK_NAME_MIN_LEN = 3;

    /** C++ CheckIfEnoughPay(ePayType_Diamond, 20)（CSUserMgr_GCMsg.cpp:612）。 */
    public static final int CHANGE_NICK_NAME_DIAMOND_COST = 20;

    /** C++ eNormal。 */
    public static final int E_NORMAL = 0;

    /** C++ eEC_NullUser = -131055。 */
    public static final int E_NULL_USER = -131055;

    /** C++ eEC_NickNameCollision = -130909。 */
    public static final int E_NICK_NAME_COLLISION = -130909;

    /** C++ eEC_NickNameNotAllowed = -130861。 */
    public static final int E_NICK_NAME_NOT_ALLOWED = -130861;

    /** C++ eEC_NickNameTooShort = -130757。 */
    public static final int E_NICK_NAME_TOO_SHORT = -130757;

    /** C++ eEC_DiamondNotEnough = -130771。 */
    public static final int E_DIAMOND_NOT_ENOUGH = -130771;

    /** GCToCS.MsgNum.eMsgToGSToCSFromGC_AskComleteUserInfo。 */
    public static final int MSG_ID_COMPLETE_INFO = 8195;

    /** GCToCS.MsgNum.eMsgToGSToCSFromGC_AskChangeNickName。 */
    public static final int MSG_ID_CHANGE_NICK_NAME = 8286;

    /** GCToCS.MsgNum.eMsgToGSToCSFromGC_AskChangeheaderId。 */
    public static final int MSG_ID_CHANGE_HEADER_ID = 8500;

    private UserProfileConsts() {
    }
}
