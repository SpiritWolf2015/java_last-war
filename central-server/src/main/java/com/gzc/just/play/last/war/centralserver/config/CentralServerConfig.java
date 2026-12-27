package com.gzc.just.play.last.war.centralserver.config;

import java.util.ArrayList;
import java.util.List;
import javax.inject.Inject;
import javax.inject.Singleton;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.common.layer.process.ProcessService;
@Singleton
public class CentralServerConfig implements ProcessService {

    /** 由图构造的默认实例。 */
    @Inject
    public CentralServerConfig() {
    }
    private static final Logger LOGGER = LoggerFactory.getLogger(CentralServerConfig.class);

    private int centralServerId;

    private String centralServerName;

    private String centralServerListenIp;

    private int centralServerListenPort;

    private int centralServerMaxMsgSize;

    private String dbHost;

    private int dbPort;

    private String dbName;

    private String redisHost;

    private int redisPort;

    private long matchQueueTimeout;

    private int matchTeamMinSize;

    private int matchTeamMaxSize;

    private int matchMaxTeamsPerGame;

    private long battleMaxDuration;

    private int battleMinPlayers;

    private int battleMaxPlayers;

    private long battleRoomTTL;

    private int guildMaxMembers;

    private int guildLevelMax;

    private int questMaxActive;

    private long questExpireTime;

    private long rankingUpdateInterval;

    private int rankingCacheSize;

    private String logServerIp;

    private int logServerPort;

    /** 由启动壳显式调用。 */
    public void init() {
        LOGGER.info("CentralServerConfig initialized:");
        LOGGER.info("- CentralServer ID: {}, Name: {}", centralServerId, centralServerName);
        LOGGER.info("- Listen on: {}:{}", centralServerListenIp, centralServerListenPort);
        LOGGER.info("- Database: {}:{}/{}", dbHost, dbPort, dbName);
        LOGGER.info("- Redis: {}:{}", redisHost, redisPort);
        LOGGER.info("- Match Config: Team Size {}-{}, Timeout: {}ms",
            matchTeamMinSize, matchTeamMaxSize, matchQueueTimeout);
        LOGGER.info("- Battle Config: Players {}-{}, Max Duration: {}ms, Room TTL: {}ms",
            battleMinPlayers, battleMaxPlayers, battleMaxDuration, battleRoomTTL);
        LOGGER.info("- Guild Config: Max Members: {}, Max Level: {}",
            guildMaxMembers, guildLevelMax);
        LOGGER.info("- Quest Config: Max Active: {}, Expire Time: {}ms",
            questMaxActive, questExpireTime);
        LOGGER.info("- Ranking Config: Update Interval: {}ms, Cache Size: {}",
            rankingUpdateInterval, rankingCacheSize);
        LOGGER.info("- Log Server: {}:{}", logServerIp, logServerPort);
    }

    // Getter 方法
    public int getCentralServerId() {
        return centralServerId;
    }

    public String getCentralServerName() {
        return centralServerName;
    }

    public String getCentralServerListenIp() {
        return centralServerListenIp;
    }

    public int getCentralServerListenPort() {
        return centralServerListenPort;
    }

    public int getCentralServerMaxMsgSize() {
        return centralServerMaxMsgSize;
    }

    public String getDbHost() {
        return dbHost;
    }

    public int getDbPort() {
        return dbPort;
    }

    public String getDbName() {
        return dbName;
    }

    public String getRedisHost() {
        return redisHost;
    }

    public int getRedisPort() {
        return redisPort;
    }

    public long getMatchQueueTimeout() {
        return matchQueueTimeout;
    }

    public int getMatchTeamMinSize() {
        return matchTeamMinSize;
    }

    public int getMatchTeamMaxSize() {
        return matchTeamMaxSize;
    }

    public int getMatchMaxTeamsPerGame() {
        return matchMaxTeamsPerGame;
    }

    public long getBattleMaxDuration() {
        return battleMaxDuration;
    }

    public int getBattleMinPlayers() {
        return battleMinPlayers;
    }

    public int getBattleMaxPlayers() {
        return battleMaxPlayers;
    }

    public long getBattleRoomTTL() {
        return battleRoomTTL;
    }

    public int getGuildMaxMembers() {
        return guildMaxMembers;
    }

    public int getGuildLevelMax() {
        return guildLevelMax;
    }

    public int getQuestMaxActive() {
        return questMaxActive;
    }

    public long getQuestExpireTime() {
        return questExpireTime;
    }

    public long getRankingUpdateInterval() {
        return rankingUpdateInterval;
    }

    public int getRankingCacheSize() {
        return rankingCacheSize;
    }

    public String getLogServerIp() {
        return logServerIp;
    }

    public int getLogServerPort() {
        return logServerPort;
    }

    public List<Integer> getAvailableMaps() {
        List<Integer> maps = new ArrayList<>();
        maps.add(1);
        maps.add(2);
        maps.add(3);
        maps.add(4);
        maps.add(5);
        return maps;
    }
}
