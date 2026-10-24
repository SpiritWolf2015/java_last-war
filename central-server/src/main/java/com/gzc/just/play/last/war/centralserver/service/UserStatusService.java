package com.gzc.just.play.last.war.centralserver.service;

import com.gzc.just.play.last.war.centralserver.cache.StatusCache;

import com.gzc.just.play.last.war.centralserver.quest.QuestManager;

import com.gzc.just.play.last.war.centralserver.repository.StatusRepository;
import com.gzc.just.play.last.war.centralserver.service.persistence.AsyncPersistenceManager;
import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.common.net.NetUtils;
import com.gzc.just.play.last.war.protobuf.cs.cstogs.CSToGS;
import com.gzc.just.play.last.war.protobuf.gc.gctocs.GCToCS;
import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import io.netty.channel.ChannelHandlerContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import jakarta.annotation.PostConstruct;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;


/**
 * 用户服务
 * 管理用户信息、状态和好友关系
 */
@Service("userStatusService")
public class UserStatusService {
    private static final Logger logger = LoggerFactory.getLogger(UserStatusService.class);
    @org.springframework.beans.factory.annotation.Autowired
    private com.gzc.just.play.last.war.centralserver.hero.HeroOwnershipService heroOwnershipService;

    @org.springframework.beans.factory.annotation.Autowired
    private com.gzc.just.play.last.war.centralserver.config.cs.CsUserCfgManager csUserCfgManager;
    
    private final StatusRepository statusRepository;
    private final StatusCache statusCache;
    private final AsyncPersistenceManager asyncPersistenceManager;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private QuestManager questManager;


    // 用户名索引 (Name -> UserID)
    // In a distributed system, this should also be in Redis
    private final Map<String, Long> nameIndex = new ConcurrentHashMap<>();

    // 用户好友关系（用户ID -> 好友ID集合）
    // TODO: Move to FriendRepository/FriendService with persistence
    private final Map<Long, Set<Long>> userFriends = new ConcurrentHashMap<>();
    
    // 在线用户（用户ID -> 登录时间）
    private final Map<Long, Long> onlineUsers = new ConcurrentHashMap<>();

    // Gate 会话身份链：nsid <-> userId
    private final Map<Integer, Long> nsidToUserId = new ConcurrentHashMap<>();
    private final Map<Long, Integer> userIdToNsid = new ConcurrentHashMap<>();

    
    public UserStatusService(StatusRepository statusRepository, 
                           StatusCache statusCache,
                           AsyncPersistenceManager asyncPersistenceManager) {
        this.statusRepository = statusRepository;
        this.statusCache = statusCache;
        this.asyncPersistenceManager = asyncPersistenceManager;
    }

    @PostConstruct
    public void init() {
        // Initialize name index from DB? Or lazy load?
        // For All-in-One, maybe we want to load some initial data if empty?
        logger.info("UserService initialized");
    }
    
    /**
     * 处理用户登录请求 (Central Server Core Logic)
     */
    public void handleUserLogin(int nsid, GCToCS.Login login, ChannelHandlerContext gateCtx) {
        String name = login.getName();
        int platform = login.getPlatform(); // Assuming this is used for something
        
        logger.info("Processing login for user: {}, platform: {}, nsid: {}", name, platform, nsid);
        
        User user = findUserByName(name);
        
        if (user != null) {
            // 老用户
            logger.info("User found: ID={}, Name={}", user.getUserId(), name);
        } else {
            // 新用户 - 注册逻辑
            user = new User();
            user.setUsername(name);
            user.setNickname("Nick_" + name);
            user.setPasswordHash("default_hash"); // Should be proper hash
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
            user.setStatus(User.UserStatus.ONLINE);
            user.setIsOnline(true);
            
            // Save to DB (Sync for first creation to get ID)
            user = statusRepository.save(user);

            
            // Update Cache
            statusCache.put(user);
            nameIndex.put(name, user.getUserId());
            
            // Initialize friends
            userFriends.put(user.getUserId(), new HashSet<>());
            
            logger.info("New user registered: ID={}, Name={}", user.getUserId(), name);
        }

        bindUserSession(nsid, user.getUserId());
        
        // 设置在线状态
        setOnline(user.getUserId());
        initializeUserQuestState(user.getUserId());
        
        // 发送登录成功消息给客户端 (UserBaseInfo)
        sendLoginSuccess(gateCtx, nsid, user);
    }


    private User findUserByName(String name) {
        // 1. Try local index
        Long userId = nameIndex.get(name);
        if (userId != null) {
            return getUser(userId);
        }
        
        // 2. Try DB by name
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
        // 1. Try Cache
        Optional<User> cachedUser = statusCache.get(userId);
        if (cachedUser.isPresent()) {
            return cachedUser.get();
        }
        
        // 2. Try DB
        Optional<User> dbUser = statusRepository.findById(userId);
        if (dbUser.isPresent()) {
            statusCache.put(dbUser.get());
            return dbUser.get();
        }
        
        return null;
    }

    private void sendLoginSuccess(ChannelHandlerContext gateCtx, int nsid, User user) {
        try {
            // 1. 构造 GSToGC.UserBaseInfo
            GSToGC.UserBaseInfo userBaseInfo = GSToGC.UserBaseInfo.newBuilder()
                .setMsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyUserBaseInfo)
                .setGuid(user.getUserId())
                .setName(user.getUsername())
                .setNickname(user.getNickname() != null ? user.getNickname() : user.getUsername())
                .setHeadid(user.getHeadId() != null ? user.getHeadId() : 1)
                .setSex(user.getGender() != null ? user.getGender() : 1)
                .setLevel(user.getLevel())
                .setCurscore(user.getRankScore() != null ? user.getRankScore() : 0)
                .setCurdiamoand(user.getGems() != null ? user.getGems() : 0)
                .setCurgold(user.getGold() != null ? user.getGold() : 0)
                .build();
                
            // 2. 构造 CSToGS.OrderPostToGC (包装消息)
            CSToGS.OrderPostToGC.UserNetInfo userNetInfo = CSToGS.OrderPostToGC.UserNetInfo.newBuilder()
                .setGcnid(nsid)
                .build();
                
            CSToGS.OrderPostToGC order = CSToGS.OrderPostToGC.newBuilder()
                .setMsgid(CSToGS.MsgID.eMsgToGSFromCS_OrderPostToGC)
                .addUsernetinfo(userNetInfo)
                .setOthermsgid(GSToGC.MsgID.eMsgToGCFromGS_NotifyUserBaseInfo_VALUE) 
                .setOthermsg(userBaseInfo.toByteString())
                .build();
            
            // 3. 发送给 Gate Server
            NetUtils.sendMsg(gateCtx.channel(), 24581, order); // 24581 = OrderPostToGC
            
            logger.info("Sent login success response to Gate for user {}", user.getUsername());
            
            // 4. 发送 HeroList
            sendHeroList(gateCtx, nsid, user.getUserId());
            // 5. 发送大厅英雄列表（221，对齐 C++ CCSUser::SynUser_AllHeroList）
            sendCsHeroList(gateCtx, nsid, user.getUserId());
            
        } catch (Exception e) {
            logger.error("Failed to send login success response", e);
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
            logger.debug("Sent HeroList to Gate for nsid {}", nsid);
        } catch (Exception e) {
            logger.error("Failed to send HeroList", e);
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
                    com.gzc.just.play.last.war.centralserver.config.cs.SHeroBuyCfg buyCfg =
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
            logger.debug("Sent NotifyCSHeroList to nsid {}, heroes={}", nsid, heroIds.size());
        } catch (Exception e) {
            logger.error("Failed to send NotifyCSHeroList", e);
        }
    }

    private boolean isFreeHero(int heroId) {
        com.gzc.just.play.last.war.centralserver.config.cs.SHeroBuyCfg buyCfg =
                csUserCfgManager.getHeroClientMatchMap().get(heroId);
        return buyCfg != null && buyCfg.hasFreeConsume();
    }

    /**
     * 处理用户完善信息请求
     */
    public void handleCompleteUserInfo(int nsid, GCToCS.CompleteInfo completeInfo, ChannelHandlerContext gateCtx) {
        String nickname = completeInfo.getNickname();
        int headId = completeInfo.getHeadid();
        int sex = completeInfo.getSex();
        
        logger.info("Processing complete user info for nsid {}: nickname={}, headId={}, sex={}", 
                nsid, nickname, headId, sex);

        Long userId = resolveUserIdByNsid(nsid);
        if (userId == null || userId <= 0) {
            logger.warn("No bound user for nsid {}, reject complete info request", nsid);
            sendAskRet(gateCtx, nsid, 8195, 1);
            return;
        }

        User user = getUser(userId);
        if (user == null) {
            logger.warn("Bound user {} for nsid {} not found while completing profile", userId, nsid);
            sendAskRet(gateCtx, nsid, 8195, 2);
            return;
        }

        if (nickname != null && !nickname.isBlank()) {
            user.setNickname(nickname);
        }
        if (headId > 0) {
            user.setHeadId(headId);
        }
        if (sex > 0) {
            user.setGender(sex);
        }
        saveUser(user);
        sendAskRet(gateCtx, nsid, 8195, 0);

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
            
            NetUtils.sendServerMessage(gateCtx.channel(), 24581, order);
        } catch (Exception e) {
            logger.error("Failed to send AskRet", e);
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
        info.put("email", "test@example.com"); // Placeholder
        info.put("level", user.getLevel());
        info.put("score", user.getRankScore());
        info.put("createTime", user.getCreateTime().toInstant(ZoneOffset.UTC).toEpochMilli());
        info.put("status", onlineUsers.containsKey(userId) ? "online" : "offline");
        info.put("location", "login"); // Placeholder
        info.put("gameMode", "normal"); // Placeholder
        info.put("clan", "None"); // Placeholder
        info.put("avatar", "default.png"); // Placeholder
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
            user.setStatus(onlineUsers.containsKey(userId) ? User.UserStatus.ONLINE : User.UserStatus.OFFLINE);
        }
        return user;
    }
    
    /**
     * 更新用户状态
     */
    public boolean updateUserStatus(Long userId, Map<String, Object> statusInfo) {
        User user = getUser(userId);
        if (user == null) {
            logger.warn("User {} not found for status update", userId);
            return false;
        }
        
        boolean changed = false;
        // 更新状态
        if (statusInfo.containsKey("status")) {
            String statusStr = statusInfo.get("status").toString();
            try {
                User.UserStatus newStatus = User.UserStatus.valueOf(statusStr.toUpperCase());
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
        
        // Handle other fields if User entity supports them
        
        if (changed) {
            saveUser(user);
        }
        
        logger.debug("Updated status for user: {}", userId);
        return true;
    }

    private void saveUser(User user) {
        // Update Cache
        statusCache.put(user);
        // Async Persist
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
        
        userFriends.computeIfAbsent(userId, k -> new HashSet<>()).add(friendId);
        userFriends.computeIfAbsent(friendId, k -> new HashSet<>()).add(userId);
        
        logger.info("Added friendship between user {} and {}", userId, friendId);
        return true;
    }
    
    /**
     * 删除好友关系
     */
    public boolean removeFriend(Long userId, Long friendId) {
        if (getUser(userId) == null || getUser(friendId) == null) {
            return false;
        }
        
        if (userFriends.containsKey(userId)) userFriends.get(userId).remove(friendId);
        if (userFriends.containsKey(friendId)) userFriends.get(friendId).remove(userId);
        
        logger.info("Removed friendship between user {} and {}", userId, friendId);
        return true;
    }
    
    /**
     * 设置用户在线状态
     */
    public void setOnline(Long userId) {
        onlineUsers.put(userId, System.currentTimeMillis());
        User user = getUser(userId);
        if (user != null) {
            user.setStatus(User.UserStatus.ONLINE);
            user.setIsOnline(true);
            saveUser(user);
        }

        logger.debug("User {} is now online", userId);
    }
    
    /**
     * 设置用户离线状态
     */
    public void setOffline(Long userId) {
        onlineUsers.remove(userId);
        User user = getUser(userId);
        if (user != null) {
            user.setStatus(User.UserStatus.OFFLINE);
            user.setIsOnline(false);
            saveUser(user);
        }

        logger.debug("User {} is now offline", userId);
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
            logger.warn("Failed to initialize quests for user {}", userId, e);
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
        // approximate, only counts cached/known
        return nameIndex.size(); // or better query repo count
    }
    
    /**
     * 用户登录 (Simple version)
     */
    public Map<String, Object> login(Object request) {
        // Use handleUserLogin for real logic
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
            logger.info("Added {} exp to user {}", amount, userId);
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
            logger.info("Added {} gold to user {}", amount, userId);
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
            logger.info("Added {} gems to user {}", amount, userId);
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
            logger.info("Recovered {} power for user {}", amount, userId);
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
                logger.info("Consumed {} power for user {}", amount, userId);
            }
            return success;
        }
        return false;
    }
    
    /**
     * 获取排名前N的玩家
     */
    public List<User> getTopPlayers(int limit) {
        // TODO: This should be a DB query
        return new ArrayList<>();
    }
    
    /**
     * 检查用户是否在线
     */
    public boolean isUserOnline(Long userId) {
        return onlineUsers.containsKey(userId);
    }
}
