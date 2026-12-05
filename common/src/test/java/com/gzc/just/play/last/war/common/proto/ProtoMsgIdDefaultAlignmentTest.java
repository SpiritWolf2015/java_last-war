package com.gzc.just.play.last.war.common.proto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 协议消息 ID 默认值全量对齐的源码锁。
 *
 * 对齐 C++ `ThirdFunc/ProtoFile/` 下 26 个 proto：所有消息 ID 字段 SHALL 带
 * `[default = ...]`，构造点 SHALL 显式设置消息 ID；删除任一 default 或
 * 去掉任一显式设置即真红。基线内嵌，SHALL NOT 依赖外部只读目录在 CI 上存在。
 */
@DisplayName("协议消息 ID 默认值全量对齐")
class ProtoMsgIdDefaultAlignmentTest {

    private static final Pattern MESSAGE = Pattern.compile("^\\s*message\\s+(\\w+)");

    private static final Pattern FIELD = Pattern.compile(
        "^\\s*(optional|required|repeated)\\s+(\\S+)\\s+(\\w+)\\s*=\\s*(\\d+)\\s*(\\[[^\\]]*\\])?");

    private static final Pattern DEFAULT = Pattern.compile("\\[default\\s*=\\s*([^\\]]+?)\\s*\\]");

    private static final Set<String> ENUM_TYPES = Set.of("MsgID", "MsgNum", "MsgId");

    private static final String[] BASELINE = {
        "BSToGC.proto|AskGateAddressRet|mgsid|1|eMsgToGCFromBS_AskGateAddressRet",
        "BSToGC.proto|ClinetLoginCheckRet|mgsid|1|eMsgToGCFromBS_OneClinetLoginCheckRet",
        "BSToGS.proto|AskRegister|mgsid|1|eMsgToGSFromBS_AskRegisterRet",
        "BSToGS.proto|OneUserLoginToken|msgid|1|eMsgToGSFromBS_OneUserLoginToken",
        "BSToLS.proto|AskRegister|msgid|1|eMsgToLSFromBS_AskRegister",
        "CSToDB.proto|UpdateCDKeyInfo|msgid|1|eUpdateCDKeyInfo",
        "CSToDB.proto|InsertCDKeyInfo|msgid|1|eInsertCDKeyInfo",
        "CSToDB.proto|CDKeyEvents|msgid|1|eInsertCDKeyEvents",
        "CSToDB.proto|UpdateUserMail|msgid|1|eUpdateUserGameMail_DBCallBack",
        "CSToDB.proto|QueryNotice|msgid|1|eQueryNotice_DBCall",
        "CSToDB.proto|ExeSQL_Call|msgid|1|eExeSQL_Call",
        "CSToDB.proto|ChangeNickName|msgid|1|eChangeNickName_DBCall",
        "CSToDB.proto|AlterItem|mgsid|1|eAlterItem_DBCall",
        "CSToDB.proto|DeleteNotice|mgsid|1|eDeleteNotice_DBCall",
        "CSToDB.proto|InsertNotice|mgsid|1|eInsertNotice_DBCall",
        "CSToDB.proto|AlterSNSList|mgsid|1|eAlterSNSList_DBCall",
        "CSToDB.proto|QueryObjIdxReq|msgid|1|eQueryObjId_DBCallBack",
        "CSToDB.proto|NicknameConflict|mgsid|1|eNicknameConflict_DBCallBack",
        "CSToDB.proto|BuyGoods|mgsid|1|eBuyGoods_DBCallBack",
        "CSToDB.proto|UpdateGameMail|mgsid|1|eUpdateGameMail_DBCallBack",
        "CSToDB.proto|InsertUser|mgsid|1|eInsertUser_DBCallBack",
        "CSToDB.proto|UpdateUser|mgsid|1|eUpdateUser_DBCallBack",
        "CSToDB.proto|CheckNameReq|mgsid|1|eCheckNickNameDBCallBack",
        "CSToDB.proto|QueryUserReq|msgid|1|eQueryUser_DBCallBack",
        "CSToGS.proto|AskPing|mgsid|1|eMsgToGSFromCS_AskPingRet",
        "CSToGS.proto|AskRegisteRet|msgid|1|eMsgToGSFromCS_AskRegisteRet",
        "CSToGS.proto|UserNetInfo|msgid|1|eMsgToGSFromCS_OrderPostToGC",
        "CSToGS.proto|OrderKickoutGC|msgid|1|eMsgToGSFromCS_OrderKickoutGC",
        "CSToGS.proto|OneSSConnected|msgid|1|eMsgToGSFromCS_OneSSConnected",
        "CSToGS.proto|UserConnectedSS|msgid|1|eMsgToGSFromCS_UserConnectedSS",
        "CSToGS.proto|UserDisConnectedSS|msgid|1|eMsgToGSFromCS_UserDisConnectedSS",
        "CSToMail.proto|UserMailReq|mgsid|1|eMsg_AskNickNameMailListReq",
        "CSToMail.proto|UserMailRes|mgsid|1|eMsg_AskNickNameMailListRes",
        "CSToRC.proto|QueryCDkeyInfoResp|msgid|1|eMsgCS2RC_AskQueryCDkeyResp",
        "CSToRC.proto|AddMailResp|msgid|1|eMsgCS2RC_AskAddOneMailResp",
        "CSToRC.proto|AskRegistRsp|msgid|1|eMsgCS2RC_AskRegistRsp",
        "CSToRC.proto|AllServerInfo|msgid|1|eMsgCS2RC_AllServerInfo",
        "CSToRC.proto|ServerUserInfo|msgid|1|eMsgCS2RC_ServerUserInfo",
        "CSToRC.proto|AllNoticeInfo|msgid|1|eMsgCS2RC_AllNoticeInfo",
        "CSToRC.proto|AddNoticeResp|msgid|1|eMsgCS2RC_AddNoticeResp",
        "CSToRC.proto|DeleteNoticeResp|msgid|1|eMsgCS2RC_DeleteNoticeResp",
        "CSToSS.proto|SSGameFuncSwitch|msgid|1|eMsgToSSFromCS_NotifySSGameSwitch",
        "CSToSS.proto|NotifySSGuideBattleEnd|msgid|1|eMsgToSSFromCS_NotifySSGuideBattleEnd",
        "CSToSS.proto|ReportSSMsg|msgid|1|eMsgToSSFromCS_ReportSSMsg",
        "CSToSS.proto|AskRegisteRet|msgid|1|eMsgToSSFromCS_AskRegisteRet",
        "CSToSS.proto|OrderBeginNewBattle|msgid|1|eMsgToSSFromCS_OrderBeginNewBattle",
        "CSToSS.proto|NotifyBattleStateChange|msgid|1|eMsgToSSFromCS_NotifyBattleStateChange",
        "CSToSS.proto|NotifyUsetNetInfoChange|msgid|1|eMsgToSSFromCS_NotifyUsetNetInfoChange",
        "CSToSS.proto|PingRet|msgid|1|eMsgToSSFromCS_AskPingRet",
        "CSToSS.proto|NotifyBuffCfgList|msgid|1|eMsgToSSFromCS_NotifyBuffCfgList",
        "CSToSS.proto|NotifySkillCfgList|msgid|1|eMsgToSSFromCS_NotifySkillCfgList",
        "CSToSS.proto|NotifyNPCCfgList|msgid|1|eMsgToSSFromCS_NotifyNPCCfgList",
        "CSToSS.proto|NotifyHeroCfgList|msgid|1|eMsgToSSFromCS_NotifyHeroCfgList",
        "CSToSS.proto|NotifyShopCfgList|msgid|1|eMsgToSSFromCS_NotifyShopCfgList",
        "CSToSS.proto|NotifyGoodsCfgList|msgid|1|eMsgToSSFromCS_NotifyGoodsCfgList",
        "CSToSS.proto|NotifyPublicLuaStr|msgid|1|eMsgToSSFromCS_NotifyPublicLuaStr",
        "CSToSS.proto|NotifyRunesCfgList|msgid|1|eMsgToSSFromCS_NotifyRunesCfgList",
        "CSToSS.proto|NotifyRunesSlotCfgList|msgid|1|eMsgToSSFromCS_NotifyRunesSlotCfgList",
        "CSToSS.proto|NotifyWildMonsterCfgList|msgid|1|eMsgToSSFromCS_NotifyWildMonsterCfgList",
        "CSToSS.proto|NotifyUserInfoChange|msgid|1|eMsgToSSFromCS_NotifyUserInfoChange",
        "CSToSS.proto|NotifyNewSkillCfgList|msgid|1|eMsgToSSFromCS_NotifyNewSkillCfgList",
        "CSToSS.proto|NotifySkillModelAccountCfgCfgList|msgid|1|eMsgToSSFromCS_NotifySkillModelAccountCfgCfgList",
        "CSToSS.proto|NotifySkillModelRangeCfgList|msgid|1|eMsgToSSFromCS_NotifySkillModelRangeCfgList",
        "CSToSS.proto|NotifySkillModelLeadingCfgList|msgid|1|eMsgToSSFromCS_NotifySkillModelLeadingCfgList",
        "CSToSS.proto|NotifySkillModelEmitCfgList|msgid|1|eMsgToSSFromCS_NotifySkillModelEmitCfgList",
        "CSToSS.proto|NotifySkillModelBufCfgList|msgid|1|eMsgToSSFromCS_NotifySkillModelBufCfgList",
        "CSToSS.proto|NotifySkillModelSummonCfgList|msgid|1|eMsgToSSFromCS_NotifySkillModelSummonCfgList",
        "CSToSS.proto|NotifySkillModelMoveCfgList|msgid|1|eMsgToSSFromCS_NotifySkillModelMoveCfgList",
        "CSToSS.proto|NotifySkillModelSwitchCfgList|msgid|1|eMsgToSSFromCS_NotifySkillModelSwitchCfgList",
        "CSToSS.proto|NotifySkillModelPurificationCfgList|msgid|1|eMsgToSSFromCS_NotifySkillModelPurificationCfgList",
        "CSToSS.proto|NotifySkillModelLinkCfgList|msgid|1|eMsgToSSFromCS_NotifySkillModelLinkCfgList",
        "CSToSS.proto|NotifyPassitiveSkillCfgList|msgid|1|eMsgToSSFromCS_NotifyPassitiveSkillCfgList",
        "CSToSS.proto|NotifyPassitiveEffectBloodSeekCfgList|msgid|1|"
            + "eMsgToSSFromCS_NotifyPassitiveEffectBloodSeekCfgList",
        "CSToSS.proto|NotifyPassitiveEffectReboundCfgList|msgid|1|eMsgToSSFromCS_NotifyPassitiveEffectReboundCfgList",
        "CSToSS.proto|NotifyPassitiveEffectReliveCfgList|msgid|1|eMsgToSSFromCS_NotifyPassitiveEffectReliveCfgList",
        "CSToSS.proto|NotifyRobotAICfgList|msgid|1|eMsgToSSFromCS_NotifyRobotAICfgList",
        "CSToSS.proto|NotifyRobotAIPathCfgList|msgid|1|eMsgToSSFromCS_NotifyRobotAIPathCfgList",
        "CSToSS.proto|NotifyOBUser|msgid|1|eMsgToSSFromCS_NotifyOBUser",
        "CSToSS.proto|NotifyUserReconnectGame|msgid|1|eMsgToSSFromCS_NotifyUserReconnectGame",
        "CSToSS.proto|BattleKickOneUser|msgid|1|eMsgToSSFromCS_BattleKickOneUser",
        "CSToSS.proto|CreateBattle|msgid|1|eMsgToSSFromCS_CreateBattle",
        "CSToSS.proto|NotifyUserOnline|msgid|1|eMsgToSSFromCS_OneUserOnline",
        "CSToSS.proto|NotifyUserOffline|msgid|1|eMsgToSSFromCS_OneUserOffline",
        "CSToSS.proto|FinishBattleResponse|msgid|1|eMsgToSSFromCS_FinishBattleResponse",
        "DBToCS.proto|CDKeyEvents|mgsid|1|eQueryCDKeyEvents_CallBack",
        "DBToCS.proto|QueryAllAccount|mgsid|1|eQueryAllAccount_CallBack",
        "DBToCS.proto|MailCallBack|mgsid|1|eMail_CallBack",
        "DBToCS.proto|QueryNotice|mgsid|1|eQueryNotice_CallBack",
        "DBToCS.proto|ChangeNickname|mgsid|1|eChangeNickname_CallBack",
        "DBToCS.proto|BuyGoods|mgsid|1|eBuyGoodsCallBack",
        "DBToCS.proto|CheckNameRsp|mgsid|1|eCheckNickNameLogicCallBack",
        "DBToCS.proto|QueryUser|msgid|1|eQueryUser_DBCallBack",
        "DBToCS.proto|QueryAllUser|msgid|1|eQueryAllUser_CallBack",
        "GCToBS.proto|AskGateAddress|msgnum|1|eMsgToBSFromGC_AskGateAddress",
        "GCToBS.proto|OneClinetLogin|msgnum|1|eMsgToBSFromGC_OneClinetLogin",
        "GCToCS.proto|AskOneTaskRewards|msgnum|1|eMsgToGSToCSFromGC_AskOneTaskRewards",
        "GCToCS.proto|CDKReq|msgnum|1|eMsgToGSToCSFromGC_CDKReq",
        "GCToCS.proto|CurtUIEvent|msgnum|1|eMsgToGSToCSFromGC_UIEvent",
        "GCToCS.proto|AskRecoinRune|msgnum|1|eMsgToGSToCSFromGC_AskRecoinRune",
        "GCToCS.proto|BlackListOnlineInfo|msgnum|1|eMsgToGSToCSFromGC_AskBlackListOnlineInfo",
        "GCToCS.proto|AddCSGMCmd|msgnum|1|eMsgToGSToCSFromGC_GmCmd",
        "GCToCS.proto|NotifyOneMatchNeedOneRet|msgnum|1|eMsgToGSToCSFromGC_NotifyOneMatchNeedOneRet",
        "GCToCS.proto|AskChangeheaderId|msgnum|1|eMsgToGSToCSFromGC_AskChangeheaderId",
        "GCToCS.proto|ChangeNickName|msgnum|1|eMsgToGSToCSFromGC_AskChangeNickName",
        "GCToCS.proto|AskCreateMatchTeam|msgnum|1|eMsgToGSToCSFromGC_AskCreateMatchTeam",
        "GCToCS.proto|AskAddMatchTeam|msgnum|1|eMsgToGSToCSFromGC_AskAddMatchTeam",
        "GCToCS.proto|AskRemoveMatchTeam|msgnum|1|eMsgToGSToCSFromGC_AskRemoveMatchTeam",
        "GCToCS.proto|AskInviteJoinMatchTeam|msgnum|1|eMsgToGSToCSFromGC_AskInviteJoinMatchTeam",
        "GCToCS.proto|AskStartMatch|msgnum|1|eMsgToGSToCSFromGC_AskStartMatch",
        "GCToCS.proto|AskStopMatch|msgnum|1|eMsgToGSToCSFromGC_AskStopMatch",
        "GCToCS.proto|RequestMatchTeamList|msgnum|1|eMsgToGSToCSFromGC_RequestMatchTeamList",
        "GCToCS.proto|AskGoodscfg|msgnum|1|eMsgToGSToCSFromGC_AskGoodscfg",
        "GCToCS.proto|AskCSCreateGuideBattle|msgnum|1|eMsgToGSToCSFromGC_AskGuideBattle",
        "GCToCS.proto|AskQuickBattle|msgnum|1|eMsgToGSToCSFromGC_AskQuickBattle",
        "GCToCS.proto|AskStopQuickBattle|msgnum|1|eMsgToGSToCSFromGC_AskStopQuickBattle",
        "GCToCS.proto|AskCreateRoom|msgnum|1|eMsgToGSToCSFromGC_AskCreateRoom",
        "GCToCS.proto|AskAddRoom|msgnum|1|eMsgToGSToCSFromGC_AskAddRoom",
        "GCToCS.proto|AskLeaveRoom|msgnum|1|eMsgToGSToCSFromGC_AskLeaveRoom",
        "GCToCS.proto|AskChangeRoomSeat|msgnum|1|eMsgToGSToCSFromGC_AskChangeRoomSeat",
        "GCToCS.proto|AskReadyRoom|msgnum|1|eMsgToGSToCSFromGC_AskReadyRoom",
        "GCToCS.proto|AskCancelRoom|msgnum|1|eMsgToGSToCSFromGC_AskCancelRoom",
        "GCToCS.proto|AskStartRoom|msgnum|1|eMsgToGSToCSFromGC_AskStartRoom",
        "GCToCS.proto|AskReEnterRoom|msgnum|1|eMsgToGSToCSFromGC_AskReEnterRoom",
        "GCToCS.proto|AskChatInRoom|msgnum|1|eMsgToGSToCSFromGC_AskChatInRoom",
        "GCToCS.proto|AskGetMailGift|msgnum|1|eMsgToGSToCSFromGC_AskGetMailGift",
        "GCToCS.proto|AskMailInfo|msgnum|1|eMsgToGSToCSFromGC_AskMailInfo",
        "GCToCS.proto|AskBuyGoods|msgnum|1|eMsgToGSToCSFromGC_AskBuyGoods",
        "GCToCS.proto|UserAskGetCLReward|msgnum|1|eMsgToGSToCSFromGC_UserAskGetCLReward",
        "GCToCS.proto|Notice|msgnum|1|eMsgToGSToCSFromGC_Notice",
        "GCToCS.proto|AskCurtNotice|msgnum|1|eMsgToGSToCSFromGC_AskCurtNotice",
        "GCToCS.proto|CompleteInfo|msgnum|1|eMsgToGSToCSFromGC_AskComleteUserInfo",
        "GCToCS.proto|AskAddToSNSList|msgnum|1|eMsgToGSToCSFromGC_AskAddToSNSList",
        "GCToCS.proto|AskCanInviteFriends|msgnum|1|eMsgToGSToCSFromGC_AskCanInviteFriends",
        "GCToCS.proto|AskAddToSNSListByID|msgnum|1|eMsgToGSToCSFromGC_AskAddToSNSListByID",
        "GCToCS.proto|AskRemoveFromSNSList|msgnum|1|eMsgToGSToCSFromGC_AskRemoveFromSNSList",
        "GCToCS.proto|AskSendMsgToUser|msgnum|1|eMsgToGSToCSFromGC_AskSendMsgToUser",
        "GCToCS.proto|AskInviteFriendsToBattle|msgnum|1|eMsgToGSToCSFromGC_AskInviteFriendsToBattle",
        "GCToCS.proto|AskQueryUserByNickName|msgnum|1|eMsgToGSToCSFromGC_AskQueryUserByNickName",
        "GCToCS.proto|GCReplyAddFriendRequst|msgnum|1|eMsgToGSToCSFromGC_GCReplyAddFriendRequst",
        "GCToCS.proto|GuideCSStepComp|msgnum|1|eMsgToGSToCSFromGC_CompCSGuideStepId",
        "GCToCS.proto|GCReplyInviteToBattle|msgnum|1|eMsgToGSToCSFromGC_GCReplyInviteToBattle",
        "GCToCS.proto|Login|msgnum|1|eMsgToGSToCSFromGC_AskLogin",
        "GCToCS.proto|UserGameInfo|msgnum|1|eMsgToGSToCSFromGC_AskUserGameInfo",
        "GCToCS.proto|BuyRunes|msgnum|1|eMsgToGSToCSFromGC_BUYRunes",
        "GCToCS.proto|EuipRunes|msgnum|1|eMsgToGSToCSFromGC_EuipRunes",
        "GCToCS.proto|UnEuipRunes|msgnum|1|eMsgToGSToCSFromGC_UnloadRunes",
        "GCToCS.proto|ComposeRunes|msgnum|1|eMsgToGSToCSFromGC_ComposeRunes",
        "GCToCS.proto|ReconnectToGame|msgnum|1|eMsgToGSToCSFromGC_AskReconnectGame",
        "GCToCS.proto|ComGuideStepID|msgnum|1|eMsgToGSToCSFromGC_AskGuideStepId",
        "GCToCS.proto|AskRoomList|msgnum|1|eMsgToGSToCSFromGC_AskRoomList",
        "GCToLS.proto|AskLogin|msgid|1|eMsgToLSFromGC_AskLogin",
        "GCToSS.proto|AskSSGuideStepComp|msgid|1|eMsgToGSToSSFromGC_AskGuideStepComp",
        "GCToSS.proto|HerosBattleInfo|msgid|1|eMsgToGSToSSFromGC_AskHerosBattleInfo",
        "GCToSS.proto|AskHeroAttributesInfo|msgid|1|eMsgToGSToSSFromGC_AskHeroAttributesInfo",
        "GCToSS.proto|AskQuickBattleEnd|msgid|1|eMsgToSSFromGS_AskQuickBattleEnd",
        "GCToSS.proto|AskPingSS|msgnum|1|eMsgToGSToSSFromGC_AskPingSS",
        "GCToSS.proto|AskEnterBattle|msgnum|1|eMsgToGSToSSFromGC_AskEnterBattle",
        "GCToSS.proto|MoveDir|msgnum|1|eMsgToGSToSSFromGC_AskMoveDir",
        "GCToSS.proto|StopMove|msgnum|1|eMsgToGSToSSFromGC_AskStopMove",
        "GCToSS.proto|BuyGoods|msgnum|1|eMsgToGSToSSFromGC_AskBuyGoods",
        "GCToSS.proto|UseGoods|msgnum|1|eMsgToGSToSSFromGC_AskUseGoods",
        "GCToSS.proto|SellGoods|msgnum|1|eMsgToGSToSSFromGC_AskSellGoods",
        "GCToSS.proto|MoveGoods|msgnum|1|eMsgToGSToSSFromGC_AskMoveGoods",
        "GCToSS.proto|ReportBattleLoadingState|msgnum|1|eMsgToGSToSSFromGC_ReportBattleLoadingState",
        "GCToSS.proto|UseSkill|msgnum|1|eMsgToGSToSSFromGC_AskUseSkill",
        "GCToSS.proto|LockTar|msgnum|1|eMsgToGSToSSFromGC_AskLockTarget",
        "GCToSS.proto|ReportAltarStrawSolder|msgnum|1|eMsgToGSToSSFromGC_ReportAltarStrawSolder",
        "GCToSS.proto|Absorb|msgnum|1|eMsgToGSToSSFromGC_AskAbsorbMonster",
        "GCToSS.proto|GasExplosion|msgnum|1|eMsgToGSToSSFromGC_AskGasExplosion",
        "GCToSS.proto|BuReborn|msgnum|1|eMsgToGSToSSFromGC_AskBuyRebornHero",
        "GCToSS.proto|GMCmd|msgnum|1|eMsgToGSToSSFromGC_GMCmd",
        "GCToSS.proto|StepID|msgnum|1|eMsgToGSToSSFromGC_StepId",
        "GCToSS.proto|AutoAtk|msgnum|1|eMsgToGSToSSFromGC_AskAutoAttack",
        "GCToSS.proto|GuideJumpToHall|msgnum|1|eMsgToGSToSSFromGC_AskGuideEndJumpToHall",
        "GCToSS.proto|AskReconnect|msgnum|1|eMsgToGSToSSFromGC_AskReconnect",
        "GCToSS.proto|MoveTar|msgnum|1|eMsgToGSToSSFromGC_AskMovePos",
        "GCToSS.proto|AskBornNPC|msgnum|1|eMsgToGSToSSFromGC_AskBornNPC",
        "GCToSS.proto|AlwaysAutoAtk|msgnum|1|eMsgToGSToSSFromGC_AskAlwaysAutoAtk",
        "GCToSS.proto|TrySeleceHero|msgnum|1|eMsgToGSToSSFromGC_AskTrySelectHero",
        "GCToSS.proto|SelectHero|msgnum|1|eMsgToGSToSSFromGC_AskSelectHero",
        "GCToSS.proto|SelectRunePage|msgnum|1|eMsgToGSToSSFromGC_AskSelectRunePage",
        "GCToSS.proto|LoadComplete|msgnum|1|eMsgToGSToSSFromGC_ReportLoadBattleComplete",
        "GSToBS.proto|AskRegister|mgsid|1|eMsgToBSFromGS_AskRegister",
        "GSToBS.proto|ReportAllClientInf|msgid|1|eMsgToBSFromGS_ReportAllClientInfo",
        "GSToCS.proto|UserOffLine|mgsid|1|eMsgToCSFromGS_UserOffLine",
        "GSToCS.proto|Asking|mgsid|1|eMsgToCSFromGS_AskPing",
        "GSToCS.proto|ReportGetSomeMsg|mgsid|1|eMsgToCSFromGS_ReportGetSomeMsg",
        "GSToCS.proto|AskRegiste|msgid|1|eMsgToCSFromGS_AskRegiste",
        "GSToCS.proto|ReportGCMsg|msgid|1|eMsgToCSFromGS_ReportGCMsg",
        "GSToGC.proto|NotifyUpdateAllTask|msgid|1|eMsgToGCFromGS_UpdateAllTask",
        "GSToGC.proto|NotifyUpdateAllDailyTask|msgid|1|eMsgToGCFromGS_UpdateAllDailyTask",
        "GSToGC.proto|NotifyAddOneTask|msgid|1|eMsgToGCFromGS_AddOneTask",
        "GSToGC.proto|NotifyUpdateOneTask|msgid|1|eMsgToGCFromGS_UpdateOneTask",
        "GSToGC.proto|NotifyDelOneTask|msgid|1|eMsgToGCFromGS_DelOneTask",
        "GSToGC.proto|NotifyRewardsOneTask|msgid|1|eMsgToGCFromGS_RewardsOneTask",
        "GSToGC.proto|NotifyMailRet|msgid|1|eMsgToGCFromGS_NotifyMailRet",
        "GSToGC.proto|NotifyIsOnSS|msgid|1|eMsgToGCFromCS_NotifyIsOnSS",
        "GSToGC.proto|NotifyOtherItemInfo|msgid|1|eMsgToGCFromGS_NotifyOtherItemInfo",
        "GSToGC.proto|RecoinRuneRet|msgid|1|eMsgToGCFromGS_RecoinRuneRet",
        "GSToGC.proto|UnloadRune|msgid|1|eMsgToGCFromGS_UnloadRune",
        "GSToGC.proto|GuideCSStepInfo|msgid|1|eMsgToGCFromGS_GuideResp",
        "GSToGC.proto|GuideAward|msgid|1|eMsgToGCFromGS_GuideAward",
        "GSToGC.proto|GuideKillsInfo|msgid|1|eMsgToGCFromCS_GuideKillsInfo",
        "GSToGC.proto|NotifyUserLvInfo|msgid|1|eMsgToGCFromGS_NotifyUserLvInfo",
        "GSToGC.proto|NotifyNewHeaderid|msgid|1|eMsgToGCFromGS_NotifyNewHeaderid",
        "GSToGC.proto|NotifyOneMatchNeedOne|msgid|1|eMsgToGCFromGS_NotifyOneMatchNeedOne",
        "GSToGC.proto|NotifyNewNickname|msgid|1|eMsgToGCFromGS_NotifyNewNickname",
        "GSToGC.proto|NotifyRunesList|msgid|1|eMsgToGCFromGS_NotifyRunesList",
        "GSToGC.proto|NotifyRemoveCommodity|msgid|1|eMsgToGCFromGS_NotifyRemoveCommodity",
        "GSToGC.proto|NotifyGetNewCommodity|msgid|1|eMsgToGCFromGS_NotifyGetNewCommodity",
        "GSToGC.proto|NotifyMatchTeamBaseInfo|msgid|1|eMsgToGCFromGS_NotifyMatchTeamBaseInfo",
        "GSToGC.proto|NotifyMatchTeamPlayerInfo|msgid|1|eMsgToGCFromGS_NotifyMatchTeamPlayerInfo",
        "GSToGC.proto|NotifyMatchTeamSwitch|msgid|1|eMsgToGCFromGS_NotifyMatchTeamSwitch",
        "GSToGC.proto|NotifyMatchInviteJoin|msgid|1|eMsgToGCFromGS_NotifyMatchInviteJoin",
        "GSToGC.proto|NotifyHerosInfo|msgid|1|eMsgToGCFromBS_NotifyHerosInfo",
        "GSToGC.proto|NotifyGoodsExpired|msgid|1|eMsgToGCFromBS_NotifyGoodsExpired",
        "GSToGC.proto|DelAndSortMail|msgid|1|eMsgToGCFromGS_NotifyIfMailDelAndSort",
        "GSToGC.proto|MailInfo|msgid|1|eMsgToGCFromGS_NotifyMailInfo",
        "GSToGC.proto|NotifyMailList|msgid|1|eMsgToGCFromGS_NotifyUserMail",
        "GSToGC.proto|GoodsBuyCfgInfo|msgid|1|eMsgToGCFromGS_NotifyGoodsCfgInfo",
        "GSToGC.proto|HeroAttributes|msgid|1|eMsgToGCFromGS_NotifyHeroAttributes",
        "GSToGC.proto|HeroAssist|msgid|1|eMsgToGCFromGS_NotifyHeroAssist",
        "GSToGC.proto|BattleMatcherCount|msgid|1|eMsgToGCFromGS_NotifyBattleMatherCount",
        "GSToGC.proto|BattleSpanTime|msgid|1|eMsgToGCFromGS_NotifyBattleSpanTime",
        "GSToGC.proto|BattleDelayTime|msgid|1|eMsgToGCFromGS_NotifyBattleDelayTime",
        "GSToGC.proto|UserBaseUpLv|msgid|1|eMsgToGCFromGS_NotifyUserBaseUpLv",
        "GSToGC.proto|SecondGuideTask|msgid|1|eMsgToGCFromGs_NotifySecondaryGuideTask",
        "GSToGC.proto|GameTips|msgid|1|eMsgToGCFromGS_NotifyGuideTips",
        "GSToGC.proto|NotifyUserReturnBattleRoom|msgid|1|eMsgToGCFromGS_NotifyUserReturnBattleRoom",
        "GSToGC.proto|BroadcastBattleHeroInfo|msgid|1|eMsgToGCFromGS_BroadcastBattleHeroInfo",
        "GSToGC.proto|GuideLastStep|msgid|1|eMsgToGCFromCS_NotifyGuideLastComStep",
        "GSToGC.proto|NotifyUserCLDays|msgid|1|eMsgToGCFromGS_NotifyUserCLDays",
        "GSToGC.proto|GameNotice|msgid|1|eMsgToGCFromGS_NotifyNotice",
        "GSToGC.proto|GuideSteps|msgid|1|eMsgToGCFromGS_NotifyUserGuideSetups",
        "GSToGC.proto|PingRet|msgid|1|eMsgToGCFromGS_GCAskPingRet",
        "GSToGC.proto|NotifyQueryNickNameRet|msgid|1|eMsgToGCFromGS_NotifyQueryNickNameRet",
        "GSToGC.proto|NotifyUserSNSList|msgnum|1|eMsgToGCFromGS_NotifyUserSNSList",
        "GSToGC.proto|NotifyBattleManagerChange|msgid|1|eMsgToGCFromGS_NotifyBattleManagerChange",
        "GSToGC.proto|NotifyBeAddFriendMs|msgnum|1|eMsgToGCFromGS_NotifyBeAddFriendMsg",
        "GSToGC.proto|NotifyMsgFromUser|msgnum|1|eMsgToGCFromGS_NotifyMsgFromUser",
        "GSToGC.proto|NotifyUserSNSListChange|msgnum|1|eMsgToGCFromGS_NotifyUserSNSListChange",
        "GSToGC.proto|UserBeInvitedToBattle|msgnum|1|eMsgToGCFromGS_UserBeInvitedToBattle",
        "GSToGC.proto|NotifyAFPData|msgnum|1|eMsgToGCFromGS_NotifyAFPData",
        "GSToGC.proto|UserBaseInfo|msgid|1|eMsgToGCFromGS_NotifyUserBaseInfo",
        "GSToGC.proto|NotifySystemAnnounce|msgid|1|eMsgToGCFromGS_NotifySystemAnnounce",
        "GSToGC.proto|NetClash|msgid|1|eMsgToGCFromGS_NotifyNetClash",
        "GSToGC.proto|WarningToSelectHero|msgid|1|eMsgToGCFromGS_WarningToSelectHero",
        "GSToGC.proto|NotifySkillModelLeading|msgid|1|eMsgToGCFromGS_NotifySkillModelLeading",
        "GSToGC.proto|AskRet|msgid|1|eMsgToGCFromGS_GCAskRet",
        "GSToGC.proto|NotifyCSHeroList|msgid|1|eMsgToGCFromGS_NotifyCSHeroList",
        "GSToGC.proto|HeroList|msgid|1|eMsgToGCFromGS_NotifyHeroList",
        "GSToGC.proto|BattleBaseInfo|msgid|1|eMsgToGCFromGS_NotifyBattleBaseInfo",
        "GSToGC.proto|RoomBaseInfo|msgid|1|eMsgToGCFromGS_NotifyRoomBaseInfo",
        "GSToGC.proto|PosInfo|msgid|1|eMsgToGCFromGS_NotifyBattleSeatPosInfo",
        "GSToGC.proto|BattleStateChange|msgid|1|eMsgToGCFromGS_NotifyBattleStateChange",
        "GSToGC.proto|CurBattleChange|msgid|1|eMsgToGCFromGS_NotifyCurBattleChange",
        "GSToGC.proto|GOAppear|msgid|1|eMsgToGCFromGS_NotifyGameObjectAppear",
        "GSToGC.proto|DisappearInfo|msgid|1|eMsgToGCFromGS_NotifyGameObjectDisappear",
        "GSToGC.proto|FreeState|msgid|1|eMsgToGCFromGS_NotifyGameObjectFreeState",
        "GSToGC.proto|RunningState|msgid|1|eMsgToGCFromGS_NotifyGameObjectRunState",
        "GSToGC.proto|PrepareSkillState|msgid|1|eMsgToGCFromGS_NotifyGameObjectPrepareSkillState",
        "GSToGC.proto|ReleasingSkillState|msgid|1|eMsgToGCFromGS_NotifyGameObjectReleaseSkillState",
        "GSToGC.proto|UsingSkillState|msgid|1|eMsgToGCFromGS_NotifyGameObjectUsingSkillState",
        "GSToGC.proto|LastingSkillState|msgid|1|eMsgToGCFromGS_NotifyGameObjectLastingSkillState",
        "GSToGC.proto|DeadState|msgid|1|eMsgToGCFromGS_NotifyGameObjectDeadState",
        "GSToGC.proto|GoodsInfo|msgid|1|eMsgToGCFromGS_NotifyGoodsInf",
        "GSToGC.proto|BattleLoadingState|msgid|1|eMsgToGCFromGS_NotifyBattleLoadingState",
        "GSToGC.proto|HeroInfo|msgid|1|eMsgToGCFromGS_NotifyBattleHeroInfo",
        "GSToGC.proto|ChatInRoom|msgid|1|eMsgToGCFromGS_ChatInRoom",
        "GSToGC.proto|SkillHitTar|msgid|1|eMsgToGCFromGS_NotifySkillHitTarget",
        "GSToGC.proto|HPChange|msgid|1|eMsgToGCFromGS_NotifyHPChange",
        "GSToGC.proto|MpChange|msgid|1|eMsgToGCFromGS_NotifyMPChange",
        "GSToGC.proto|TryToChooseHero|msgid|1|eMsgToGCFromGS_NotifyTryToChooseHero",
        "GSToGC.proto|NotifyChooseHeroTimeEnd|msgid|1|eMsgToGCFromGS_NotifyChooseHeroTimeEnd",
        "GSToGC.proto|SkillEntityInfo|msgid|1|eMsgToGCFromGS_NotifySkillEntityInfo",
        "GSToGC.proto|FPInfo|msgid|1|eMsgToGCFromGS_NotifyFightPropertyInfo",
        "GSToGC.proto|NotifyHPInfo|msgid|1|eMsgToGCFromGS_NotifyHPInfo",
        "GSToGC.proto|NotifyMPInfo|msgid|1|eMsgToGCFromGS_NotifyMPInfo",
        "GSToGC.proto|NotifyHeroInfo|msgid|1|eMsgToGCFromGS_NotifyHeroInfo",
        "GSToGC.proto|NotifySkillInfo|msgid|1|eMsgToGCFromGS_NotifySkillInfo",
        "GSToGC.proto|BattleFinish|msgid|1|eMsgToGCFromGS_NotifyBattleFinish",
        "GSToGC.proto|Exp|msgid|1|eMsgToGCFromGS_NotifyExpInfo",
        "GSToGC.proto|LevelInfo|msgid|1|eMsgToGCFromGS_NotifyHeroLevelInfo",
        "GSToGC.proto|AbsorbBegin|msgid|1|eMsgToGCFromGS_NotifyAbsorbBegin",
        "GSToGC.proto|AbsorbRes|msgid|1|eMsgToGCFromGS_NotifyAbsorbMonsterResult",
        "GSToGC.proto|CancelAbsorb|msgid|1|eMsgToGCFromGS_NotifyCancelAbsorbSkill",
        "GSToGC.proto|UserGameInfo|msgid|1|eMsgToGCFromGS_NotifyUserGameInfo",
        "GSToGC.proto|HeroKills|msgid|1|eMsgToGCFromGS_NotifyHeroKills",
        "GSToGC.proto|CurDeadTimes|msgid|1|eMsgToGCFromGS_NotifyCurDeadTimes",
        "GSToGC.proto|CurCP|msgid|1|eMsgToGCFromGS_NotifyCurCP",
        "GSToGC.proto|CurAtkSpeed|msgid|1|eMsgToGCFromGS_NotifyCurAtkSpeed",
        "GSToGC.proto|FuryVal|msgid|1|eMsgToGCFromGS_NotifyFuryValue",
        "GSToGC.proto|FuryState|msgid|1|eMsgToGCFromGS_NotifyFuryState",
        "GSToGC.proto|NotifyHeroReborn|msgid|1|eMsgToGCFromGS_NotifyHeroReborn",
        "GSToGC.proto|RebornTimes|msgid|1|eMsgToGCFromGS_NotifyHeroRebornTimes",
        "GSToGC.proto|RebornSuccess|msgid|1|eMsgToGCFromGS_NotifyBuyRebornSuccess",
        "GSToGC.proto|PersonCPChange|msgid|1|eMsgToGCFromGS_NotifyPersonalCPChange",
        "GSToGC.proto|BroadcastBatteleRes|msgid|1|eMsgToGCFromGS_BroadCurBattleResult",
        "GSToGC.proto|BroadcastBattelePersonalRes|msgid|1|eMsgToGCFromGS_BroadBattlePersonalResult",
        "GSToGC.proto|BroadcastBuildingDestory|msgid|1|eMsgToGCFromGS_BroadBuildingDestroyByWho",
        "GSToGC.proto|HeroMoveInfo|msgid|1|eMsgToGCFromGS_NotifyBattleSeatPosInfo",
        "GSToGC.proto|PlayFinishVedio|msgid|1|eMsgToGCFromGS_BroadcastPlayFinishVedio",
        "GSToGC.proto|LeaveBattleSuccess|msgid|1|eMsgToGCFromGS_NotifyLeaveBattleSuccess",
        "GSToGC.proto|BornSoler|msgid|1|eMsgToGCFromGS_NotifyBornSolder",
        "GSToGC.proto|SkillEnd|msgid|1|eMsgToGCFromGS_NotifySkillEnd",
        "GSToGC.proto|AltarBSIco|msgid|1|eMsgToGCFromGS_NotifyAltarBSIco",
        "GSToGC.proto|GOReleaseSkill|msgid|1|eMsgToGCFromGS_NotifyGameObjectReleaseSkill",
        "GSToGC.proto|GOSkillCD|msgid|1|eMsgToGCFromGS_NotifyGameObjectSkillCD",
        "GSToGC.proto|EmitSkill|msgid|1|eMsgToGCFromGS_NotifySkillModelEmit",
        "GSToGC.proto|DestroyEmitEffect|msgid|1|eMsgToGCFromGS_NotifySkillModelEmitDestroy",
        "GSToGC.proto|HitTar|msgid|1|eMsgToGCFromGS_NotifySkillModelHitTarget",
        "GSToGC.proto|RangeEffect|msgid|1|eMsgToGCFromGS_NotifySkillModelRange",
        "GSToGC.proto|RangeEffectEnd|msgid|1|eMsgToGCFromGS_NotifySkillModelRangeEnd",
        "GSToGC.proto|SummonEffect|msgid|1|eMsgToGCFromGS_NotifySkillModelSummonEffect",
        "GSToGC.proto|BuffEffect|msgid|1|eMsgToGCFromGS_NotifySkillModelBufEffect",
        "GSToGC.proto|NotifySummonLifeTime|msgid|1|eMsgToGCFromGS_NotifySummonLifeTime",
        "GSToGC.proto|NotifySkillModelStartForceMove|msgid|1|eMsgToGCFromGS_NotifySkillModelStartForceMove",
        "GSToGC.proto|NotifySkillModelStartForceMoveStop|msgid|1|eMsgToGCFromGS_NotifySkillModelStartForceMoveStop",
        "GSToGC.proto|NotifySkillModelStartForceMoveTeleport|msgid|1|"
            + "eMsgToGCFromGS_NotifySkillModelStartForceMoveTeleport",
        "GSToGC.proto|NotifySkillModelPurification|msgid|1|eMsgToGCFromGS_NotifySkillModelPurification",
        "GSToGC.proto|NotifySkillModelStartLink|msgid|1|eMsgToGCFromGS_NotifySkillModelStartLink",
        "GSToGC.proto|NotifySkillModelStopLink|msgid|1|eMsgToGCFromGS_NotifySkillModelStopLink",
        "GSToGC.proto|NotifyPassitiveSkillRelease|msgid|1|eMsgToGCFromGS_NotifyPassitiveSkillRelease",
        "GSToGC.proto|NotifyPassitiveSkillLoad|msgid|1|eMsgToGCFromGS_NotifyPassitiveSkillLoad",
        "GSToGC.proto|NotifyPassitiveSkillUnLoad|msgid|1|eMsgToGCFromGS_NotifyPassitiveSkillUnload",
        "GSToGC.proto|NotifySkillModelEmitTurn|msgid|1|eMsgToGCFromGS_NotifySkillModelEmitTurn",
        "GSToGC.proto|NotifyBornObj|msgid|1|eMsgToSSFromCS_NotifyBornObj",
        "GSToGC.proto|NotifyReconnectInfo|msgid|1|eMsgToGCFromCS_NotifyReconnectInfo",
        "GSToGC.proto|NotifyOBReturnBattleRoom|msgid|1|eMsgToGCFromGS_NotifyOBReturnBattleRoom",
        "GSToGC.proto|NotifyOBAppear|msgid|1|eMsgToGCFromGS_NotifyOBAppear",
        "GSToGC.proto|NotifyKillNPC|msgid|1|eMsgToGCFromGS_NotifyKillNPC",
        "GSToGC.proto|NotifyAltarBSIco|msgid|1|eMsgToGCFromGS_NotifyAltarBSOk",
        "GSToGC.proto|NotifySkillUpLv|msgid|1|eMsgToGCFromGS_NotifySkillUpLv",
        "GSToGC.proto|NotifyBlastHurt|msgid|1|eMsgToGCFromGS_NotifyBlastHurt",
        "GSToGC.proto|NotifyGameObjectReliveState|msgid|1|eMsgToGCFromGS_NotifyGameObjectReliveState",
        "GSToGC.proto|NotifyCurGold|msgid|1|eMsgToGCFromGs_NotifyCurGold",
        "GSToGC.proto|NotifyCurDiamond|msgid|1|eMsgToGCFromGs_NotifyCurDiamond",
        "GSToGC.proto|GetloginRewardSuccess|msgid|1|eMsgToGCFromGS_NotifyGetloginRewardSuccess",
        "GSToGC.proto|GetloginReward_Skin|msgid|1|eMsgToGCFromGS_NotifyGetloginReward_Skin",
        "GSToGC.proto|GetloginReward_Rune|msgid|1|eMsgToGCFromGS_NotifyGetloginReward_Rune",
        "GSToGC.proto|GetloginReward_Hero|msgid|1|eMsgToGCFromGS_NotifyGetloginReward_Hero",
        "GSToGC.proto|CanInviteFriends|msgid|1|eMsgToGCFromBS_NotifyCanInviteFriends",
        "GSToGC.proto|LastHitNum|msgid|1|eMsgToGCFromBS_NotifyCurLastHitNum",
        "GSToGC.proto|AskRoomListRet|msgid|1|eMsgToGCFromGS_AskRoomListRet",
        "GSToSS.proto|UserOffLine|mgsid|1|eMsgToSSFromGS_UserOffLine",
        "GSToSS.proto|AskPing|mgsid|1|eMsgToSSFromGS_AskPing",
        "GSToSS.proto|AskRegiste|msgid|1|eMsgToSSFromGS_AskRegiste",
        "GSToSS.proto|ReportGCMsg|mgsid|1|eMsgToSSFromGS_ReportGCMsg",
        "LSToBS.proto|AskRegisterRet|msgid|1|eMsgToBSFromLS_AskRegisterRet",
        "LSToBS.proto|UserLoginToken|msgid|1|eMsgToBSFromLS_OneClinetLoginCheckRet",
        "LSToGC.proto|LoginResult|msgid|1|eMsgToGCFromLS_NotifyLoginResult",
        "LSToGC.proto|ServerBSAddr|msgid|1|eMsgToGCFromLS_NotifyServerBSAddr",
        "LSToGS.proto|AskPing|mgsid|1|eMsgToGSFromCS_AskPingRet",
        "LSToGS.proto|AskRegisteRet|msgid|1|eMsgToGSFromCS_AskRegisteRet",
        "LSToGS.proto|UserNetInfo|msgid|1|eMsgToGSFromCS_OrderPostToGC",
        "LSToGS.proto|OrderKickoutGC|msgid|1|eMsgToGSFromCS_OrderKickoutGC",
        "LSToGS.proto|OneSSConnected|msgid|1|eMsgToGSFromCS_OneSSConnected",
        "LSToGS.proto|UserConnectedSS|msgid|1|eMsgToGSFromCS_UserConnectedSS",
        "LSToSDK.proto|UserLogin91|mgsid|1|eMsgToGCFromBS_91UserLogin",
        "RCToCS.proto|QueryCDKey|msgid|1|eMsgRC2CS_AskQueryCDkey",
        "RCToCS.proto|CreateCDKey|msgid|1|eMsgRC2CS_AskCreateCDKey",
        "RCToCS.proto|AskAddMailReq|msgid|1|eMsgRC2CS_AskAddOneMail",
        "RCToCS.proto|AskRegist|msgid|1|eMsgRC2CS_AskRegist",
        "RCToCS.proto|AskServerInfo|msgid|1|eMsgRC2CS_AskServerInfo",
        "RCToCS.proto|AskServerUserInfo|msgid|1|eMsgRC2CS_AskServerUserInfo",
        "RCToCS.proto|AskNoticeInfo|msgid|1|eMsgRC2CS_AskNoticeInfo",
        "RCToCS.proto|AskAddNotice|msgid|1|eMsgRC2CS_AskAddNotice",
        "RCToCS.proto|AskDeleteNotice|msgid|1|eMsgRC2CS_AskDeleteNotice",
        "SDKToLS.proto|UserLoginRes91|mgsid|1|eMsgToGCFromBS_91UserLoginRes",
        "SSToCS.proto|GameLogSwitch|mgsid|1|eMsgToCSFromSS_AskSSGameLogSwitch",
        "SSToCS.proto|UpGuideBattleStep|mgsid|1|eMsgToCSFromSS_UpdateGuideBattleStep",
        "SSToCS.proto|BattleLog|mgsid|1|eMsgToCSFromSS_BattleLog",
        "SSToCS.proto|AskPing|mgsid|1|eMsgToCSFromSS_AskPing",
        "SSToCS.proto|ReportGotSomeMsg|mgsid|1|eMsgToCSFromSS_ReportGotSomeMsg",
        "SSToCS.proto|ReportBattleShowResult|mgsid|1|eMsgToCSFromSS_ReportBattleShowResult",
        "SSToCS.proto|AskChangeFirstWinTime|mgsid|1|eMsgToCSFromSS_AskChangeFirstWinTime",
        "SSToCS.proto|AddGold|mgsid|1|eMsgToCSFromSS_AskAddGold",
        "SSToCS.proto|AskRegiste|mgsid|1|eMsgToCSFromSS_AskRegiste",
        "SSToCS.proto|ReportBattleFinished|mgsid|1|eMsgToCSFromSS_ReportBattleFinished",
        "SSToCS.proto|AskUpdateData|mgsid|1|eMsgToCSFromSS_AskUpdateData",
        "SSToCS.proto|ReportUserOffline|mgsid|1|eMsgToCSFromSS_ReportUserOffline",
        "SSToCS.proto|AskAllCfgList|mgsid|1|eMsgToCSFromSS_AskAllCfgList",
        "SSToCS.proto|AskHeroCfgList|mgsid|1|eMsgToCSFromSS_AskHeroCfgList",
        "SSToCS.proto|AskGoodsfgList|mgsid|1|eMsgToCSFromSS_AskGoodsfgList",
        "SSToCS.proto|AskShopfgList|mgsid|1|eMsgToCSFromSS_AskShopfgList",
        "SSToCS.proto|AskPublicLuaStr|mgsid|1|eMsgToCSFromSS_AskPublicLuaStr",
        "SSToCS.proto|AskMapCfgList|mgsid|1|eMsgToCSFromSS_AskMapCfgList",
        "SSToCS.proto|AskNewSkillCfg|mgsid|1|eMsgToCSFromSS_AskNewSkillCfg",
        "SSToCS.proto|AskSkillEffectAccountCfg|mgsid|1|eMsgToCSFromSS_AskSkillEffectAccountCfg",
        "SSToCS.proto|AskSkillEffectLeadingCfg|mgsid|1|eMsgToCSFromSS_AskSkillEffectLeadingCfg",
        "SSToCS.proto|AskSkillEffectRangeCfg|mgsid|1|eMsgToCSFromSS_AskSkillEffectRangeCfg",
        "SSToCS.proto|AskSkillEffectBufCfg|mgsid|1|eMsgToCSFromSS_AskSkillEffectBufCfg",
        "SSToCS.proto|AskSkillEffectSummonCfg|mgsid|1|eMsgToCSFromSS_AskSkillEffectSummonCfg",
        "SSToCS.proto|AskSkillEffectMoveCfg|mgsid|1|eMsgToCSFromSS_AskSkillEffectMoveCfg",
        "SSToCS.proto|AskSkillEffectSwitchCfg|mgsid|1|eMsgToCSFromSS_AskSkillEffectSwitchCfg",
        "SSToCS.proto|AskPassitiveSkillCfg|mgsid|1|eMsgToCSFromSS_AskPassitiveSkillCfg",
        "SSToCS.proto|AskPassitiveEffectBloodSeekCfg|mgsid|1|eMsgToCSFromSS_AskPassitiveEffectBloodSeekCfg",
        "SSToCS.proto|AskPassitiveEffectReboundCfg|mgsid|1|eMsgToCSFromSS_AskPassitiveEffectReboundCfg",
        "SSToCS.proto|AskPassitiveEffectReliveCfg|mgsid|1|eMsgToCSFromSS_AskPassitiveEffectReliveCfg",
        "SSToCS.proto|AskUpdateGuideStep|mgsid|1|eMsgToCSFromSS_AskUpdateGuideStep",
        "SSToCS.proto|AskUserGoHall|mgsid|1|eMsgToCSFromSS_AskUserGoHall",
        "SSToCS.proto|SyncAllBattleInfo|mgsid|1|eMsgToCSFromSS_AllBattleInfo",
        "SSToCS.proto|CreateBattleResponse|mgsid|1|eMsgToCSFromSS_CreateBattleResponse",
        "SSToCS.proto|FinishBattle|mgsid|1|eMsgToCSFromSS_FinishBattle",
        "SSToGS.proto|AskPingRet|mgsid|1|eMsgToGSFromSS_AskPingRet",
        "SSToGS.proto|AskRegisteRet|mgsid|1|eMsgToGSFromSS_AskRegisteRet",
        "SSToGS.proto|UserNetInfo|msgid|1|eMsgToGSFromSS_OrderPostToGC",
        "SSToGS.proto|OrderKickoutGC|mgsid|1|eMsgToGSFromSS_OrderKickoutGC",
        "ToLog.proto|WriteLog|msgid|1|eMsgToLog_WriteLog",
    };

    private static final String[] CONSTRUCTION_SITES = {
        "gate-server/src/main/java/com/gzc/just/play/last/war/gateserver/handler/SimpleLoginHandler.java|"
            + ".setMsgid(GSToGC.MsgID.eMsgToGCFromGS_GCAskRet)",
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/robot/RobotAbsorbAction.java|"
            + ".setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskAbsorbMonster)",
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/robot/RobotAcquireTargetAction.java|"
            + ".setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskLockTarget)",
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/robot/RobotBuyItemAction.java|"
            + ".setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskBuyGoods)",
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/robot/RobotFuryExpersionAction.java|"
            + ".setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskGasExplosion)",
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/robot/RobotMoveByPathAction.java|"
            + ".setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMovePos)",
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/robot/RobotMoveToLockedTargetAction.java|"
            + ".setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskMovePos)",
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/robot/RobotPutAltarMonsterAction.java|"
            + ".setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_ReportAltarStrawSolder)",
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/robot/RobotTransHomeAction.java|"
            + ".setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill)",
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/robot/RobotUseSkillAction.java|"
            + ".setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseGoods)",
        "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/robot/RobotUseSkillAction.java|"
            + ".setMsgnum(GCToSS.MsgNum.eMsgToGSToSSFromGC_AskUseSkill)"
    };

    @Test
    @DisplayName("26 个 proto 的消息 ID 字段与 C++ 原件逐字对齐")
    void allProtoFilesAreAligned() {
        Set<String> expected = new HashSet<>();
        for (String line : BASELINE) {
            expected.add(line);
        }
        Set<String> actual = new HashSet<>();
        int fieldCount = 0;
        int defaultCount = 0;
        int messageIdCount = 0;
        for (String file : protoFiles()) {
            String source = readSource("common/src/main/proto/" + file);
            String message = "";
            for (String line : source.split("\\R")) {
                Matcher m = MESSAGE.matcher(line);
                if (m.find()) {
                    message = m.group(1);
                    continue;
                }
                m = FIELD.matcher(line);
                if (!m.find()) {
                    continue;
                }
                fieldCount++;
                Matcher d = DEFAULT.matcher(m.group(5) == null ? "" : m.group(5));
                String def = d.find() ? d.group(1) : null;
                if (def != null) {
                    defaultCount++;
                }
                if (!ENUM_TYPES.contains(m.group(2))) {
                    continue;
                }
                messageIdCount++;
                assertFalse(def == null, file + " " + message + "." + m.group(3) + " SHALL 带 default");
                actual.add(file + "|" + message + "|" + m.group(3) + "|" + m.group(4) + "|" + def);
                assertTrue(enumContains(file, m.group(2), def),
                    file + " 的 default " + def + " SHALL 在 " + m.group(2) + " 枚举中定义");
            }
        }
        assertEquals(26, protoFiles().size());
        assertEquals(1619, fieldCount);
        assertEquals(410, defaultCount);
        assertEquals(409, messageIdCount);
        assertEquals(expected, actual, "消息 ID 字段的 default SHALL 与 C++ 原件基线逐字一致");
    }

    @Test
    @DisplayName("12 个构造点 SHALL 显式设置消息 ID")
    void constructionSitesSetMsgIdExplicitly() {
        for (String site : CONSTRUCTION_SITES) {
            String[] parts = site.split("\\|", 2);
            String source = readSource(parts[0]);
            assertTrue(source.contains(parts[1]), parts[0] + " SHALL 显式设置 " + parts[1]);
        }
    }

    private static List<String> protoFiles() {
        List<String> result = new ArrayList<>();
        try (java.util.stream.Stream<Path> stream = Files.list(repoRoot().resolve("common/src/main/proto"))) {
            for (Path p : stream.toList()) {
                if (p.getFileName().toString().endsWith(".proto")) {
                    result.add(p.getFileName().toString());
                }
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot list proto files", e);
        }
        return result;
    }

    private static boolean enumContains(String file, String enumName, String value) {
        String source = readSource("common/src/main/proto/" + file);
        int start = source.indexOf("enum " + enumName);
        assertTrue(start >= 0, file + " SHALL 定义 " + enumName);
        int end = source.indexOf('}', start);
        Pattern entry = Pattern.compile("(?m)^\\s*" + Pattern.quote(value) + "\\s*=\\s*\\d+");
        return entry.matcher(source.substring(start, end)).find();
    }

    private static String readSource(String relative) {
        try {
            return Files.readString(repoRoot().resolve(relative));
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read source: " + relative, e);
        }
    }

    private static Path repoRoot() {
        Path current = Paths.get("").toAbsolutePath();
        for (int i = 0; i < 4 && current != null; i++) {
            if (Files.isRegularFile(current.resolve("common/pom.xml"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("Cannot locate repo root");
    }
}
