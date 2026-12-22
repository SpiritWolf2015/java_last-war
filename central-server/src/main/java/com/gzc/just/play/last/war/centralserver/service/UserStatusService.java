package com.gzc.just.play.last.war.centralserver.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.centralserver.cache.StatusCache;
import com.gzc.just.play.last.war.centralserver.config.AiRobotNameCfgManager;
import com.gzc.just.play.last.war.centralserver.config.cs.CsUserCfgManager;
import com.gzc.just.play.last.war.centralserver.quest.QuestManager;
import com.gzc.just.play.last.war.centralserver.repository.StatusRepository;
import com.gzc.just.play.last.war.centralserver.service.persistence.AsyncPersistenceManager;
import com.gzc.just.play.last.war.centralserver.user.UserProfileConsts;
import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.centralserver.user.model.UserStatus;
import com.gzc.just.play.last.war.common.layer.process.ProcessService;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;

/**
 * 用户服务
 * 管理用户信息、状态和好友关系
 */
public class UserStatusService implements ProcessService {
    private static final Logger LOGGER = LoggerFactory.getLogger(UserStatusService.class);

    private com.gzc.just.play.last.war.centralserver.hero.HeroOwnershipService heroOwnershipService;

    private com.gzc.just.play.last.war.centralserver.config.cs.CsUserCfgManager csUserCfgManager;

    private final StatusRepository statusRepository;

    private final StatusCache statusCache;

    private final AsyncPersistenceManager asyncPersistenceManager;

    private QuestManager questManager;

    // 用户名索引 (Name -> UserID)
    // 分布式部署下这里同样应放入 Redis
    private final Map<String, Long> nameIndex = new ConcurrentHashMap<>();

    // 用户好友关系（用户ID -> 好友ID集合）
    // TODO: 迁移到 FriendRepository/FriendService 并做持久化
    private final Map<Long, Set<Long>> userFriends = new ConcurrentHashMap<>();

    // 在线用户（用户ID -> 登录时间）
    private final Map<Long, Long> onlineUsers = new ConcurrentHashMap<>();

    // Gate 会话身份链：nsid <-> userId
    private final Map<Integer, Long> nsidToUserId = new ConcurrentHashMap<>();

    private final Map<Long, Integer> userIdToNsid = new ConcurrentHashMap<>();

    /** C++ m_AllNickNameSet：启动时从 DB 加载全部账号昵称，用于昵称冲突校验。 */
    private final Set<String> allNickNames = ConcurrentHashMap.newKeySet();

    private final AiRobotNameCfgManager aiRobotNameCfgManager;

    public UserStatusService(StatusRepository statusRepository,
        StatusCache statusCache,
        AsyncPersistenceManager asyncPersistenceManager,
        AiRobotNameCfgManager aiRobotNameCfgManager,
        CsUserCfgManager csUserCfgManager) {
        this.statusRepository = statusRepository;
        this.statusCache = statusCache;
        this.asyncPersistenceManager = asyncPersistenceManager;
        this.aiRobotNameCfgManager = aiRobotNameCfgManager;
        this.csUserCfgManager = csUserCfgManager;
    }

    /** 由启动壳显式调用。 */
    public void init() {
        for (String nickname : statusRepository.findAllNicknames()) {
            allNickNames.add(nickname);
        }
        LOGGER.info("UserService initialized, loaded {} nicknames", allNickNames.size());
    }

    /**
     * 处理用户登录请求 (Central Server Core Logic)
     */
    public void handleUserLogin(int nsid, GCToCS.Login login, ChannelHandlerContext gateCtx) {
        String name = login.getName();
        int platform = login.getPlatform(); // 假定该字段后续会被使用

        LOGGER.info("Processing login for user: {}, platform: {}, nsid: {}", name, platform, nsid);

        User user = findUserByName(name);

        if (user != null) {
            // 老用户
            LOGGER.info("User found: ID={}, Name={}", user.getUserId(), name);
        } else {
            // 新用户 - 注册逻辑
            user = new User();
            user.setUsername(name);
            user.setPasswordHash("default_hash"); // 应使用正式的哈希值
            user.setSalt("default_salt");
            user.setLevel(1);
            user.setExp(0L);
            user.setGold(0L);
            user.setGems(0L);
            user.setPower(100);
            user.setMaxPower(100L);
            user.setBattlePower(0);
            user.setWinCount(0);
            user.setLoseCount(0);
            user.setRankScore(0);
            user.setRankTier(0);
            user.setHeadId(1);
            user.setGender(1);
            user.setIsVip(false);
            user.setVipLevel(0);
            user.setCreateTime(LocalDateTime.now());
            user.setUpdateTime(LocalDateTime.now());
            user.setStatus(UserStatus.ONLINE);
            user.setIsOnline(true);

            // 落库（首次创建用同步写，以便拿到自增 id）
            user = statusRepository.save(user);

            // 更新缓存
            statusCache.put(user);
            nameIndex.put(name, user.getUserId());

            // 初始化好友列表
            userFriends.put(user.getUserId(), new HashSet<>());

            LOGGER.info("New user registered: ID={}, Name={}", user.getUserId(), name);
        }

        bindUserSession(nsid, user.getUserId());

        // 设置在线状态
        setOnline(user.getUserId());
        initializeUserQuestState(user.getUserId());

        // 发送登录成功消息给客户端 (UserBaseInfo)
        sendLoginSuccess(gateCtx, nsid, user);
    }

    private User findUserByName(String name) {
        // 1. 先查本地索引
        Long userId = nameIndex.get(name);
        if (userId != null) {
            return getUser(userId);
        }

        // 2. 按名字查数据库
        Optional<User> userOpt = statusRepository.findByUsername(name);
        if (userOpt.isPresent()) {
            User user = userOpt.get();
            statusCache.put(user);
            nameIndex.put(name, user.getUserId());
            return user;
        }

        return null;
    }

    private User getUser(Long userId) {
        // 1. 先查缓存
        Optional<User> cachedUser = statusCache.get(userId);
        if (cachedUser.isPresent()) {
            return cachedUser.get();
        }

        // 2. 再查数据库
        Optional<User> dbUser = statusRepository.findById(userId);
        if (dbUser.isPresent()) {
            statusCache.put(dbUser.get());
            return dbUser.get();
        }

        return null;
    }

    private void sendLoginSuccess(ChannelHandlerContext gateCtx, int nsid, User user) {
        sendUserBaseInfo(gateCtx, nsid, user);
        // 4. 发送 HeroList
        sendHeroList(gateCtx, nsid, user.getUserId());
        // 5. 发送大厅英雄列表（221，对齐 C++ CCSUser::SynUser_AllHeroList）
        sendCsHeroList(gateCtx, nsid, user.getUserId());
    }

    /** 下发 UserBaseInfo（对齐 C++ CCSUser::SynUser_UserBaseInfo，补全信息成功后复用）。 */
    private void sendUserBaseInfo(ChannelHandlerContext gateCtx, int nsid, User user) {
        try {
            GSToGC.UserBaseInfo userBaseInfo = GSToGC.UserBaseInfo.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyUserBaseInfo)
                .setGuid(user.getUserId())
                .setName(user.getUsername())
                .setNickname(user.getNickname() == null ? "" : user.getNickname())
                .setHeadid(user.getHeadId() != null ? user.getHeadId() : 1)
                .setSex(user.getGender() != null ? user.getGender() : 1)
                .setLevel(user.getLevel())
                .setCurscore(user.getRankScore() != null ? user.getRankScore() : 0)
                .setCurdiamoand(user.getGems() != null ? user.getGems() : 0)
                .setCurgold(user.getGold() != null ? user.getGold() : 0)
                .build();

            CSToGS.OrderPostToGC.UserNetInfo userNetInfo = CSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGcnid(nsid)
                .build();

            CSToGS.OrderPostToGC order = CSToGS.OrderPostToGC.newBuilder()
                .setMsgid(CSToGS.MsgID.eMsgToGSFromCS_OrderPostToGC)
                .addUsernetinfo(userNetInfo)
                .setOthermsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyUserBaseInfo_VALUE)
                .setOthermsg(userBaseInfo.toByteString())
                .build();

            NetUtils.sendMsg(gateCtx.channel(), 24581, order);
            LOGGER.info("Sent UserBaseInfo to Gate for user {}", user.getUsername());
        } catch (Exception e) {
            LOGGER.error("Failed to send UserBaseInfo", e);
        }
    }

    /**
     * 发送英雄列表给客户端
     */
    private void sendHeroList(ChannelHandlerContext gateCtx, int nsid, Long userId) {
        try {
            List<Integer> heroIds = heroOwnershipService != null && userId != null
                ? heroOwnershipService.ownedHeroIds(userId)
                : List.of();
            GSToGC.HeroList heroList = GSToGC.HeroList.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroList)
                .addAllHeroid(heroIds)
                .setTimeDiff(0)
                .build();

            CSToGS.OrderPostToGC.UserNetInfo userNetInfo = CSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGcnid(nsid)
                .build();

            CSToGS.OrderPostToGC order = CSToGS.OrderPostToGC.newBuilder()
                .setMsgid(CSToGS.MsgID.eMsgToGSFromCS_OrderPostToGC)
                .addUsernetinfo(userNetInfo)
                .setOthermsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyHeroList_VALUE)
                .setOthermsg(heroList.toByteString())
                .build();

            NetUtils.sendMsg(gateCtx.channel(), 24581, order);
            LOGGER.debug("Sent HeroList to Gate for nsid {}", nsid);
        } catch (Exception e) {
            LOGGER.error("Failed to send HeroList", e);
        }
    }

    /**
     * 大厅英雄列表（GSToGC.NotifyCSHeroList 221）。
     *
     * 移植 C++ CCSUser::SynUser_AllHeroList（CSUser_MsgPoster.cpp:101-128）：
     * 该消息里的 heroid 用 HeroBuyCfg 的商品 id（un32CommondityID），
     * 与战斗内使用的英雄 id（HeroCfg 的 eOT）不是同一口径，这里显式区分。
     */
    private void sendCsHeroList(ChannelHandlerContext gateCtx, int nsid, Long userId) {
        try {
            if (heroOwnershipService == null || userId == null) {
                return;
            }
            List<Integer> heroIds = heroOwnershipService.ownedHeroIds(userId);
            GSToGC.NotifyCSHeroList.Builder builder = GSToGC.NotifyCSHeroList.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyCSHeroList);
            for (int heroId : heroIds) {
                int commodityId = heroId;
                if (csUserCfgManager != null) {
                    com.gzc.just.play.last.war.common.config.cs.SHeroBuyCfg buyCfg =
                        csUserCfgManager.getHeroClientMatchMap().get(heroId);
                    if (buyCfg != null) {
                        commodityId = buyCfg.commodityID;
                    }
                }
                GSToGC.NotifyCSHeroList.HeroListCfg cfg = GSToGC.NotifyCSHeroList.HeroListCfg.newBuilder()
                    .setHeroid(commodityId)
                    .setExpiredTime(-1)
                    .setIfFree(csUserCfgManager != null && isFreeHero(heroId))
                    .build();
                builder.addHerocfg(cfg);
            }
            CSToGS.OrderPostToGC.UserNetInfo userNetInfo = CSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGcnid(nsid)
                .build();
            CSToGS.OrderPostToGC order = CSToGS.OrderPostToGC.newBuilder()
                .setMsgid(CSToGS.MsgID.eMsgToGSFromCS_OrderPostToGC)
                .addUsernetinfo(userNetInfo)
                .setOthermsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyCSHeroList_VALUE)
                .setOthermsg(builder.build().toByteString())
                .build();
            NetUtils.sendMsg(gateCtx.channel(), 24581, order);
            LOGGER.debug("Sent NotifyCSHeroList to nsid {}, heroes={}", nsid, heroIds.size());
        } catch (Exception e) {
            LOGGER.error("Failed to send NotifyCSHeroList", e);
        }
    }

    private boolean isFreeHero(int heroId) {
        com.gzc.just.play.last.war.common.config.cs.SHeroBuyCfg buyCfg =
            csUserCfgManager.getHeroClientMatchMap().get(heroId);
        return buyCfg != null && buyCfg.hasFreeConsume();
    }

    /**
     * 处理用户完善信息请求（移植 C++ CCSUserMgr::OnMsgFromGC_AskComleteUserInfo，
     * CSUserMgr_GCMsg.cpp:33-108）。
     */
    public void handleCompleteUserInfo(int nsid, GCToCS.CompleteInfo completeInfo, ChannelHandlerContext gateCtx) {
        String nickname = completeInfo.getNickname();
        int headId = completeInfo.getHeadid();
        int sex = completeInfo.getSex();

        LOGGER.info("Processing complete user info for nsid {}: nickname={}, headId={}, sex={}",
            nsid, nickname, headId, sex);

        int result = validateCompleteInfo(nickname);
        Long userId = resolveUserIdByNsid(nsid);
        User user = userId == null || userId <= 0 ? null : getUser(userId);
        if (result == UserProfileConsts.E_NORMAL && user == null) {
            result = UserProfileConsts.E_NULL_USER;
            LOGGER.warn("Bound user for nsid {} not found while completing profile", nsid);
        }
        if (result != UserProfileConsts.E_NORMAL) {
            sendAskRet(gateCtx, nsid, UserProfileConsts.MSG_ID_COMPLETE_INFO, result);
            return;
        }

        // C++ ChangeUserDbData(eUserDBType_Sex / eUserDBType_HeaderId) 后 ChangeUserNickName。
        user.setGender(sex);
        user.setHeadId(headId);
        changeUserNickName(user, nickname);
        saveUser(user);
        // C++ pcUser->SynUser_UserBaseInfo()；PostCSNotice 的公告体系 Java 侧无等价实现，
        // 按移植文档沉淀规则留【待确认】，不自造公告表。
        sendUserBaseInfo(gateCtx, nsid, user);
        LOGGER.info("Completed user profile: userId={} headId={} nickname={}", userId, headId, nickname);
        sendAskRet(gateCtx, nsid, UserProfileConsts.MSG_ID_COMPLETE_INFO, UserProfileConsts.E_NORMAL);
    }

    /** C++ OnMsgFromGC_AskComleteUserInfo 的前五道校验，顺序逐字保持。 */
    private int validateCompleteInfo(String nickname) {
        if (nickname == null || nickname.isEmpty()) {
            return UserProfileConsts.E_NICK_NAME_NOT_ALLOWED;
        }
        if (utf8Length(nickname) > UserProfileConsts.DEFAULT_NICK_NAME_LEN) {
            return UserProfileConsts.E_NICK_NAME_NOT_ALLOWED;
        }
        if (csUserCfgManager.checkInvalidWorld(nickname)) {
            return UserProfileConsts.E_NICK_NAME_NOT_ALLOWED;
        }
        if (aiRobotNameCfgManager.containsAiRobotName(nickname)) {
            return UserProfileConsts.E_NICK_NAME_COLLISION;
        }
        if (allNickNames.contains(nickname)) {
            return UserProfileConsts.E_NICK_NAME_COLLISION;
        }
        return UserProfileConsts.E_NORMAL;
    }

    /** C++ proto string 是 UTF-8，size() 计字节；Java String 需换算成 UTF-8 字节数。 */
    private static int utf8Length(String value) {
        return value.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
    }

    /** C++ CCSUserMgr::ChangeUserNickName（CSUserMgr.cpp:106-128）：erase 旧值、insert 新值。 */
    private void changeUserNickName(User user, String nickname) {
        if (nickname == null || nickname.isEmpty()) {
            LOGGER.error("nickname is empty!");
            return;
        }
        String oldNickname = user.getNickname();
        if (oldNickname != null && !oldNickname.isEmpty()) {
            allNickNames.remove(oldNickname);
        }
        user.setNickname(nickname);
        allNickNames.add(nickname);
    }

    /**
     * 处理改名请求（移植 C++ OnMsgFromGC_AskChangeNickname，CSUserMgr_GCMsg.cpp:590-648）。
     */
    public void handleChangeNickName(int nsid, GCToCS.ChangeNickName msg, ChannelHandlerContext gateCtx) {
        String nickname = msg.getNewnickname();
        Long userId = resolveUserIdByNsid(nsid);
        User user = userId == null || userId <= 0 ? null : getUser(userId);
        if (user == null) {
            sendAskRet(gateCtx, nsid, UserProfileConsts.MSG_ID_CHANGE_NICK_NAME,
                UserProfileConsts.E_NULL_USER);
            return;
        }
        int result = UserProfileConsts.E_NORMAL;
        if (nickname == null || utf8Length(nickname) < UserProfileConsts.CHANGE_NICK_NAME_MIN_LEN) {
            result = UserProfileConsts.E_NICK_NAME_TOO_SHORT;
        }
        if (result == UserProfileConsts.E_NORMAL && allNickNames.contains(nickname)) {
            result = UserProfileConsts.E_NICK_NAME_COLLISION;
        }
        long gems = user.getGems() == null ? 0L : user.getGems();
        if (result == UserProfileConsts.E_NORMAL
            && gems < UserProfileConsts.CHANGE_NICK_NAME_DIAMOND_COST) {
            result = UserProfileConsts.E_DIAMOND_NOT_ENOUGH;
        }
        if (result != UserProfileConsts.E_NORMAL) {
            sendAskRet(gateCtx, nsid, UserProfileConsts.MSG_ID_CHANGE_NICK_NAME, result);
            return;
        }
        user.setGems(gems - UserProfileConsts.CHANGE_NICK_NAME_DIAMOND_COST);
        // C++ pcUser->SynCurDiamond()（CSUser_MsgPoster.cpp:294-299）。
        sendNotifyCurDiamond(gateCtx, nsid, user.getGems());
        sendNotifyNewNickname(gateCtx, nsid, user.getUserId(), nickname);
        changeUserNickName(user, nickname);
        saveUser(user);
        LOGGER.info("Changed nickname: userId={} nickname={}", userId, nickname);
        sendAskRet(gateCtx, nsid, UserProfileConsts.MSG_ID_CHANGE_NICK_NAME, UserProfileConsts.E_NORMAL);
    }

    /** 处理改头像请求（移植 CCSUser::AskChangeheaderId，CSUser.cpp:1050-1071）。 */
    public void handleChangeHeaderId(int nsid, GCToCS.AskChangeheaderId msg, ChannelHandlerContext gateCtx) {
        Long userId = resolveUserIdByNsid(nsid);
        User user = userId == null || userId <= 0 ? null : getUser(userId);
        if (user == null) {
            sendAskRet(gateCtx, nsid, UserProfileConsts.MSG_ID_CHANGE_HEADER_ID,
                UserProfileConsts.E_NULL_USER);
            return;
        }
        int headerId = msg.getNewheaderid();
        user.setHeadId(headerId);
        sendNotifyNewHeaderId(gateCtx, nsid, user.getUserId(), headerId);
        saveUser(user);
        LOGGER.info("Changed header: userId={} headerId={}", userId, headerId);
    }

    /** C++ CCSUser::SynCurDiamond（CSUser_MsgPoster.cpp:294-299）。 */
    private void sendNotifyCurDiamond(ChannelHandlerContext gateCtx, int nsid, long diamond) {
        GSToGC.NotifyCurDiamond notify = GSToGC.NotifyCurDiamond.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGs_NotifyCurDiamond)
            .setDiamond(diamond)
            .build();
        sendToClient(gateCtx, nsid, GSToGC.MsgID.eMsgToGCFromGs_NotifyCurDiamond_VALUE, notify);
    }

    /** C++ PostMsgToGC_NotifyNewNickname（CSUser_MsgPoster.cpp:508-514）。 */
    private void sendNotifyNewNickname(ChannelHandlerContext gateCtx, int nsid, Long userId,
        String nickname) {
        GSToGC.NotifyNewNickname notify = GSToGC.NotifyNewNickname.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyNewNickname)
            .setGuid(userId)
            .setNewnickname(nickname)
            .build();
        sendToClient(gateCtx, nsid, GSToGC.MsgID.eMsgToGCFromGS_NotifyNewNickname_VALUE, notify);
    }

    /** C++ PostMsgToGC_NotifyNewHeaderid（CSUser_MsgPoster.cpp:516-522）。 */
    private void sendNotifyNewHeaderId(ChannelHandlerContext gateCtx, int nsid, Long userId,
        int headerId) {
        GSToGC.NotifyNewHeaderid notify = GSToGC.NotifyNewHeaderid.newBuilder()
            .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyNewHeaderid)
            .setGuid(userId)
            .setNewheaderid(headerId)
            .build();
        sendToClient(gateCtx, nsid, GSToGC.MsgID.eMsgToGCFromGS_NotifyNewHeaderid_VALUE, notify);
    }

    /** 经 Gate 的 CSToGS.OrderPostToGC 下发客户端消息。 */
    private void sendToClient(ChannelHandlerContext gateCtx, int nsid, int otherMsgId,
        com.google.protobuf.MessageLite message) {
        try {
            CSToGS.OrderPostToGC.UserNetInfo userNetInfo = CSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGcnid(nsid)
                .build();
            CSToGS.OrderPostToGC order = CSToGS.OrderPostToGC.newBuilder()
                .setMsgid(CSToGS.MsgID.eMsgToGSFromCS_OrderPostToGC)
                .addUsernetinfo(userNetInfo)
                .setOthermsgid(otherMsgId)
                .setOthermsg(message.toByteString())
                .build();
            NetUtils.sendMsg(gateCtx.channel(), 24581, order);
        } catch (Exception e) {
            LOGGER.error("Failed to send client message, otherMsgId={}", otherMsgId, e);
        }
    }

    /**
     * 发送 AskRet 响应
     */
    private void sendAskRet(ChannelHandlerContext gateCtx, int nsid, int askId, int errorCode) {
        try {
            GSToGC.AskRet askRet = GSToGC.AskRet.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_GCAskRet)
                .setAskid(askId)
                .setErrorcode(errorCode)
                .build();

            CSToGS.OrderPostToGC.UserNetInfo userNetInfo = CSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGcnid(nsid)
                .build();

            CSToGS.OrderPostToGC order = CSToGS.OrderPostToGC.newBuilder()
                .setMsgid(CSToGS.MsgID.eMsgToGSFromCS_OrderPostToGC)
                .addUsernetinfo(userNetInfo)
                .setOthermsgid(GSToGC.MsgID.eMsgToGCFromGS_GCAskRet_VALUE)
                .setOthermsg(askRet.toByteString())
                .build();

            // gateCtx.channel() 是 acceptor 侧连接，pipeline 只有 addNettyCodec，
            // SHALL 走写 ByteBuf 的 sendMsg，否则消息被静默丢弃。
            NetUtils.sendMsg(gateCtx.channel(), 24581, order);
        } catch (Exception e) {
            LOGGER.error("Failed to send AskRet", e);
        }
    }

    /**
     * 获取用户信息 (Compatibility method)
     */
    public Map<String, Object> getUserInfo(Long userId) {
        User user = getUser(userId);
        if (user == null) {
            return null;
        }

        Map<String, Object> info = new HashMap<>();
        info.put("userId", user.getUserId());
        info.put("name", user.getUsername());
        info.put("email", "test@example.com"); // 占位数据
        info.put("level", user.getLevel());
        info.put("score", user.getRankScore());
        info.put("createTime", user.getCreateTime().toInstant(ZoneOffset.UTC).toEpochMilli());
        info.put("status", onlineUsers.containsKey(userId) ? "online" : "offline");
        info.put("location", "login"); // 占位数据
        info.put("gameMode", "normal"); // 占位数据
        info.put("clan", "None"); // 占位数据
        info.put("avatar", "default.png"); // 占位数据
        info.put("online", onlineUsers.containsKey(userId));
        info.put("loginTime", onlineUsers.get(userId));

        return info;
    }

    /**
     * 获取用户对象
     */
    public User getUserInfoObject(Long userId) {
        User user = getUser(userId);
        if (user != null) {
            user.setIsOnline(onlineUsers.containsKey(userId));
            user.setStatus(onlineUsers.containsKey(userId) ? UserStatus.ONLINE : UserStatus.OFFLINE);
        }
        return user;
    }

    /**
     * 更新用户状态
     */
    public boolean updateUserStatus(Long userId, Map<String, Object> statusInfo) {
        User user = getUser(userId);
        if (user == null) {
            LOGGER.warn("User {} not found for status update", userId);
            return false;
        }

        boolean changed = false;
        // 更新状态
        if (statusInfo.containsKey("status")) {
            String statusStr = statusInfo.get("status").toString();
            try {
                UserStatus newStatus = UserStatus.valueOf(statusStr.toUpperCase());
                user.setStatus(newStatus);
                changed = true;
            } catch (IllegalArgumentException e) {
                // ignore
            }

            if ("online".equalsIgnoreCase(statusStr)) {
                onlineUsers.put(userId, System.currentTimeMillis());
                user.setIsOnline(true);
            } else if ("offline".equalsIgnoreCase(statusStr)) {
                onlineUsers.remove(userId);
                user.setIsOnline(false);
            }

        }

        // 其余字段：User 实体支持时再补充处理

        if (changed) {
            saveUser(user);
        }

        LOGGER.debug("Updated status for user: {}", userId);
        return true;
    }

    private void saveUser(User user) {
        // 更新缓存
        statusCache.put(user);
        // 异步持久化
        asyncPersistenceManager.submit(user);
    }

    /**
     * 获取在线好友列表
     */
    public Map<Long, Map<String, Object>> getOnlineFriends(Long userId) {
        Set<Long> friendIds = userFriends.get(userId);
        if (friendIds == null) {
            return new HashMap<>();
        }

        Map<Long, Map<String, Object>> onlineFriends = new HashMap<>();

        for (Long friendId : friendIds) {
            if (onlineUsers.containsKey(friendId)) {
                Map<String, Object> friendInfo = getUserInfo(friendId);
                if (friendInfo != null) {
                    onlineFriends.put(friendId, friendInfo);
                }
            }
        }

        return onlineFriends;
    }

    /**
     * 获取所有好友列表
     */
    public Map<Long, Map<String, Object>> getAllFriends(Long userId) {
        Set<Long> friendIds = userFriends.get(userId);
        if (friendIds == null) {
            return new HashMap<>();
        }

        Map<Long, Map<String, Object>> friends = new HashMap<>();

        for (Long friendId : friendIds) {
            Map<String, Object> friendInfo = getUserInfo(friendId);
            if (friendInfo != null) {
                friends.put(friendId, friendInfo);
            }
        }

        return friends;
    }

    /**
     * 添加好友关系
     */
    public boolean addFriend(Long userId, Long friendId) {
        if (getUser(userId) == null || getUser(friendId) == null) {
            return false;
        }

        friendsOf(userId).add(friendId);
        friendsOf(friendId).add(userId);

        LOGGER.info("Added friendship between user {} and {}", userId, friendId);
        return true;
    }

    /**
     * 删除好友关系
     */
    public boolean removeFriend(Long userId, Long friendId) {
        if (getUser(userId) == null || getUser(friendId) == null) {
            return false;
        }

        if (userFriends.containsKey(userId)) {
            userFriends.get(userId).remove(friendId);
        }
        if (userFriends.containsKey(friendId)) {
            userFriends.get(friendId).remove(userId);
        }

        LOGGER.info("Removed friendship between user {} and {}", userId, friendId);
        return true;
    }

    /**
     * 设置用户在线状态
     */
    public void setOnline(Long userId) {
        onlineUsers.put(userId, System.currentTimeMillis());
        User user = getUser(userId);
        if (user != null) {
            user.setStatus(UserStatus.ONLINE);
            user.setIsOnline(true);
            saveUser(user);
        }

        LOGGER.debug("User {} is now online", userId);
    }

    /**
     * 设置用户离线状态
     */
    public void setOffline(Long userId) {
        onlineUsers.remove(userId);
        User user = getUser(userId);
        if (user != null) {
            user.setStatus(UserStatus.OFFLINE);
            user.setIsOnline(false);
            saveUser(user);
        }

        LOGGER.debug("User {} is now offline", userId);
    }

    public void bindUserSession(int nsid, Long userId) {
        if (userId == null || userId <= 0) {
            return;
        }
        Long previousUserId = nsidToUserId.put(nsid, userId);
        if (previousUserId != null && !previousUserId.equals(userId)) {
            userIdToNsid.remove(previousUserId);
        }
        Integer previousNsid = userIdToNsid.put(userId, nsid);
        if (previousNsid != null && previousNsid != nsid) {
            nsidToUserId.remove(previousNsid, userId);
        }
    }

    public Long resolveUserIdByNsid(int nsid) {
        return nsidToUserId.get(nsid);
    }

    /** 按账号名解析已在内存的玩家 id（登录期顶号判定，对齐 C++ m_AllUserName2GUIDMap）。 */
    public Long resolveUserIdByName(String name) {
        return name == null ? null : nameIndex.get(name);
    }

    public Integer resolveNsidByUserId(Long userId) {
        return userId != null ? userIdToNsid.get(userId) : null;
    }

    public void clearSessionBindingByNsid(int nsid) {
        Long userId = nsidToUserId.remove(nsid);
        if (userId != null) {
            userIdToNsid.remove(userId, nsid);
        }
    }

    public void clearSessionBindingByUserId(Long userId) {
        if (userId == null) {
            return;
        }
        Integer nsid = userIdToNsid.remove(userId);
        if (nsid != null) {
            nsidToUserId.remove(nsid, userId);
        }
    }

    private void initializeUserQuestState(Long userId) {
        if (questManager == null || userId == null || userId <= 0) {
            return;
        }
        try {
            questManager.initializePlayerQuests(userId);
        } catch (Exception e) {
            LOGGER.warn("Failed to initialize quests for user {}", userId, e);
        }
    }

    /**
     * 获取在线用户数量
     */
    public int getOnlineUserCount() {
        return onlineUsers.size();
    }

    /**
     * 获取所有用户数量
     */
    public int getTotalUserCount() {
        // 近似值：只统计已缓存/已知的用户
        return nameIndex.size(); // 更合理的做法是直接查库统计数量
    }

    /**
     * 用户登录 (Simple version)
     */
    public Map<String, Object> login(Object request) {
        // 真实登录逻辑走 handleUserLogin
        return new HashMap<>();
    }

    /**
     * 用户注册
     */
    public Map<String, Object> register(Object request) {
        return new HashMap<>();
    }

    /**
     * 用户登出
     */
    public void logout(Long userId) {
        clearSessionBindingByUserId(userId);
        setOffline(userId);
    }

    /**
     * 更新用户信息
     */
    public User updateUserInfo(User user) {
        saveUser(user);
        return user;
    }

    /**
     * 增加用户经验
     */
    public void addUserExp(Long userId, long amount) {
        User user = getUser(userId);
        if (user != null) {
            user.addExp(amount);
            saveUser(user);
            LOGGER.info("Added {} exp to user {}", amount, userId);
        }
    }

    /**
     * 增加用户金币
     */
    public void addUserGold(Long userId, long amount) {
        User user = getUser(userId);
        if (user != null) {
            user.addGold(amount);
            saveUser(user);
            LOGGER.info("Added {} gold to user {}", amount, userId);
        }
    }

    /**
     * 增加用户钻石
     */
    public void addUserGems(Long userId, long amount) {
        User user = getUser(userId);
        if (user != null) {
            user.addGems(amount);
            saveUser(user);
            LOGGER.info("Added {} gems to user {}", amount, userId);
        }
    }

    /**
     * 恢复用户体力
     */
    public void recoverUserPower(Long userId, int amount) {
        User user = getUser(userId);
        if (user != null) {
            user.recoverPower(amount);
            saveUser(user);
            LOGGER.info("Recovered {} power for user {}", amount, userId);
        }
    }

    /**
     * 消耗用户体力
     */
    public boolean consumeUserPower(Long userId, int amount) {
        User user = getUser(userId);
        if (user != null) {
            boolean success = user.consumePower(amount);
            if (success) {
                saveUser(user);
                LOGGER.info("Consumed {} power for user {}", amount, userId);
            }
            return success;
        }
        return false;
    }

    /**
     * 获取排名前N的玩家
     */
    public List<User> getTopPlayers(int limit) {
        // TODO: 这里应改为数据库查询
        return new ArrayList<>();
    }

    /**
     * 检查用户是否在线
     */
    public boolean isUserOnline(Long userId) {
        return onlineUsers.containsKey(userId);
    }
    private Set<Long> friendsOf(Long userId) {
        Set<Long> set = userFriends.get(userId);
        if (set == null) {
            Set<Long> created = new HashSet<>();
            Set<Long> prev = userFriends.putIfAbsent(userId, created);
            set = prev != null ? prev : created;
        }
        return set;
    }

}
