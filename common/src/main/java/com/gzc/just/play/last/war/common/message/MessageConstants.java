package com.gzc.just.play.last.war.common.message;

/**
 * Message constants matching Unity client protocol.
 * Updated to be compatible with Unity client's message IDs.
 */
public class MessageConstants {

    // Client to Server messages (8192+)
    public static final int CG_HEARTBEAT = 8192;                    // eMsgToGSToCSFromGC_Begin
    public static final int CG_USER_LOGIN = 8193;                    // eMsgToGSToCSFromGC_AskLogin
    public static final int CG_USER_RECONNECT_GAME = 8194;           // eMsgToGSToCSFromGC_AskReconnectGame
    public static final int CG_COMPLETE_USER_INFO = 8195;            // eMsgToGSToCSFromGC_AskComleteUserInfo
    public static final int CG_USER_GAME_INFO = 8196;                // eMsgToGSToCSFromGC_AskUserGameInfo
    public static final int CG_GET_LOGIN_REWARD = 8197;              // eMsgToGSToCSFromGC_UserAskGetCLReward (reused for quick battle)
    public static final int CG_QUICK_BATTLE = 8197;                  // eMsgToGSToCSFromGC_AskQuickBattle (same as above)
    public static final int CG_LEAVE_BATTLE = 8198;                  // eMsgToGSToCSFromGC_AskLeaveBattle
    public static final int CG_CHANGE_BATTLE_SEAT = 8199;            // eMsgToGSToCSFromGC_AskChangeBattleSeat
    public static final int CG_HERO_READY = 8200;                    // eMsgToGSToCSFromGC_AskReadyBattle
    public static final int CG_SELECT_HERO = 8201;                    // eMsgToGSToCSFromGC_AskSelectHero
    public static final int CG_LOAD_COMPLETE = 8204;                  // eMsgToGSToCSFromGC_ReportLoadBattleComplete
    public static final int CG_BUY_RUNES = 8205;                     // eMsgToGSToCSFromGC_BUYRunes
    public static final int CG_EQUIP_RUNES = 8206;                    // eMsgToGSToCSFromGC_EuipRunes
    public static final int CG_UNLOAD_RUNES = 8207;                   // eMsgToGSToCSFromGC_UnloadRunes
    public static final int CG_COMPOSE_RUNES = 8208;                  // eMsgToGSToCSFromGC_ComposeRunes
    public static final int CG_EXCHANGE_GOLD = 8209;                  // eMsgToGSToCSFromGC_ExchangeGold
    public static final int CG_CREATE_BATTLE = 8210;                  // eMsgToGSToCSFromGC_AskCreateBattle
    public static final int CG_QUICK_MATCH = 8211;                    // eMsgToGSToCSFromGC_AskQuickMatch
    public static final int CG_CHAT_IN_ROOM = 8212;                     // eMsgToGSToCSFromGC_ChatInRoom
    public static final int CG_ADD_TO_BATTLE = 8213;                   // eMsgToGSToCSFromGC_AskAddBattle
    public static final int CG_BUY_GOODS = 8214;                      // eMsgToGSToCSFromGC_AskBuyGoods

    // Server to Client messages (0-100)
    public static final int GS_BEGIN = 0;                              // eMsgToGCFromGS_Begin
    public static final int GS_PING_RESP = 1;                          // eMsgToGCFromGS_GCAskPingRet
    public static final int GS_NOTIFY_USER_BASE_INFO = 2;               // eMsgToGCFromGS_NotifyUserBaseInfo
    public static final int GS_NOTIFY_SYSTEM_ANNOUNCE = 3;              // eMsgToGCFromGS_NotifySystemAnnounce
    public static final int GS_NOTIFY_NET_CLASH = 4;                    // eMsgToGCFromGS_NotifyNetClash
    public static final int GS_LOGIN_RESP = 5;                          // eMsgToGCFromGS_GCAskRet (general response)
    public static final int GS_NOTIFY_USER_ASSET_CHANGE = 6;            // eMsgToGCFromGS_NotifyUserAssetChange
    public static final int GS_NOTIFY_HERO_LIST = 7;                    // eMsgToGCFromGS_NotifyHeroList
    public static final int GS_NOTIFY_BATTLE_BASE_INFO = 8;            // eMsgToGCFromGS_NotifyBattleBaseInfo
    public static final int GS_NOTIFY_BATTLE_SEAT_POS_INFO = 9;        // eMsgToGCFromGS_NotifyBattleSeatPosInfo
    public static final int GS_NOTIFY_BATTLE_STATE_CHANGE = 10;         // eMsgToGCFromGS_NotifyBattleStateChange
    public static final int GS_NOTIFY_CUR_BATTLE_CHANGE = 11;           // eMsgToGCFromGS_NotifyCurBattleChange
    public static final int GS_NOTIFY_GAME_OBJECT_APPEAR = 12;         // eMsgToGCFromGS_NotifyGameObjectAppear
    public static final int GS_NOTIFY_GAME_OBJECT_DISAPPEAR = 13;       // eMsgToGCFromGS_NotifyGameObjectDisappear
    public static final int GS_NOTIFY_GAME_OBJECT_FREE_STATE = 14;      // eMsgToGCFromGS_NotifyGameObjectFreeState
    public static final int GS_NOTIFY_GAME_OBJECT_RUN_STATE = 15;       // eMsgToGCFromGS_NotifyGameObjectRunState
    public static final int GS_NOTIFY_BATTLE_HERO_INFO = 23;           // eMsgToGCFromGS_NotifyBattleHeroInfo
    public static final int GS_NOTIFY_BATTLE_RESULT = 24;              // eMsgToGCFromGS_NotifyBattleResult
    
    // Server to Server messages (not used by client)
    public static final int GS_SS_USER_OPERATION = 5001;              // Internal use
    public static final int SS_GS_BROADCAST = 6001;                  // Internal use
    public static final int SERVER_REGISTER = 7001;                   // Internal use
    public static final int SERVER_REGISTER_RESP = 7002;              // Internal use
    public static final int SERVER_HEARTBEAT = 7003;                 // Internal use
    public static final int LOAD_BALANCE_REPORT = 8001;               // Internal use
    public static final int USER_ASSIGN = 8002;                        // Internal use
}
