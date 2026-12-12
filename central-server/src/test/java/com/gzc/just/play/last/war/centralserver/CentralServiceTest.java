package com.gzc.just.play.last.war.centralserver;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.cache.CacheManager;
import com.gzc.just.play.last.war.centralserver.character.model.Character;
import com.gzc.just.play.last.war.centralserver.config.CentralServerConfig;
import com.gzc.just.play.last.war.centralserver.model.Player;
import com.gzc.just.play.last.war.centralserver.service.RankingService;
import com.gzc.just.play.last.war.centralserver.service.ServerStatusService;
import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.common.compat.RedisTemplate;

/** central 侧轻量 Service / 配置 / 缓存的定向单测（场景 C1.1）。 */
class CentralServiceTest {

    /** 排行榜服务的排名、榜单与好友榜。 */
    @Test
    void shouldCoverRankingService() {
        RankingService service = new RankingService();
        service.addPlayer(1L, "neo");
        service.addPlayer(2L, "other");
        assertEquals(1, service.getPlayerRank(1L));
        assertEquals(0, service.getPlayerRank(999L));
        assertEquals(2, service.getTopPlayers(5).size());
        assertEquals(1, service.getTopPlayers(1).size());
        List<Map<String, Object>> ranking = service.getRankingList("score", 5);
        assertEquals(2, ranking.size());
        assertEquals("score", ranking.get(0).get("rankingType"));
        assertEquals(1, service.getPlayerRanking(1L, "score").get("rank"));
        assertEquals(-1, service.getPlayerRanking(999L, "score").get("rank"));
        assertNotNull(service.getFriendRanking(1L, "score"));
    }

    /** 服务器状态服务的指标与状态查询。 */
    @Test
    void shouldCoverServerStatusService() {
        ServerStatusService service = new ServerStatusService();
        assertDoesNotThrow(() -> service.initialize());
        assertDoesNotThrow(() -> service.updateConnectionMetrics(10, 5));
        assertDoesNotThrow(() -> service.recordMetric("login", 1L));
        assertTrue(service.getUptime() >= 0);
        assertNotNull(service.getServerStats());
        assertNotNull(service.getServerStatus());
    }

    /** 中央服配置的 init 与全部 getter。 */
    @Test
    void shouldExposeCentralServerConfig() {
        CentralServerConfig config = new CentralServerConfig();
        config.init();
        // 配置默认值部分为 0 / null，此处只锁定全部 getter 可调用。
        assertDoesNotThrow(() -> {
            config.getCentralServerId();
            config.getCentralServerName();
            config.getCentralServerListenIp();
            config.getCentralServerListenPort();
            config.getCentralServerMaxMsgSize();
            config.getDbHost();
            config.getDbPort();
            config.getDbName();
            config.getRedisHost();
            config.getRedisPort();
            config.getMatchQueueTimeout();
            config.getMatchTeamMinSize();
            config.getMatchTeamMaxSize();
            config.getMatchMaxTeamsPerGame();
            config.getBattleMaxDuration();
            config.getBattleMinPlayers();
            config.getBattleMaxPlayers();
            config.getBattleRoomTTL();
            config.getGuildMaxMembers();
            config.getGuildLevelMax();
        });
    }

    /** 缓存管理器的用户 / 角色 / 会话 / 计数器入口（Redis 用 mock）。 */
    @Test
    void shouldCoverCacheManager() throws Exception {
        CacheManager manager = new CacheManager();
        Field field = CacheManager.class.getDeclaredField("redisTemplate");
        field.setAccessible(true);
        field.set(manager, mock(RedisTemplate.class));

        User user = new User();
        user.setUserId(1L);
        assertDoesNotThrow(() -> manager.cacheUser(user));
        assertDoesNotThrow(() -> manager.getUserFromCache(1L));
        assertDoesNotThrow(() -> manager.removeUserFromCache(1L));

        Character character = new Character();
        character.setCharacterId(2L);
        assertDoesNotThrow(() -> manager.cacheCharacter(character));
        assertDoesNotThrow(() -> manager.getCharacterFromCache(2L));
        assertDoesNotThrow(() -> manager.removeCharacterFromCache(2L));

        assertDoesNotThrow(() -> manager.cacheUserSession(1L, "session-1"));
        assertDoesNotThrow(() -> manager.getUserSessionFromCache(1L));
        assertDoesNotThrow(() -> manager.removeUserSessionFromCache(1L));
        assertDoesNotThrow(() -> manager.incrementCounter("counter-1"));
        assertDoesNotThrow(() -> manager.getCounter("counter-1"));
        assertDoesNotThrow(() -> manager.clearAllCache());
    }

    /** Player 值对象的 getter / setter。 */
    @Test
    void shouldExposePlayerFields() {
        Player player = new Player();
        player.setId(1L);
        player.setUsername("neo");
        player.setPassword("secret");
        player.setEmail("neo@example.com");
        player.setNickName("nick");
        player.setLevel(10);
        player.setExperience(100);
        player.setGold(200);
        player.setDiamond(30);
        player.setVipLevel(2);
        player.setCreateTime(1000L);
        player.setLastLoginTime(2000L);
        player.setAvatarUrl("avatar");
        assertEquals(1L, player.getId());
        assertEquals("neo", player.getUsername());
        assertEquals("secret", player.getPassword());
        assertEquals("neo@example.com", player.getEmail());
        assertEquals("nick", player.getNickName());
        assertEquals(10, player.getLevel());
        assertEquals(100, player.getExperience());
        assertEquals(200, player.getGold());
        assertEquals(30, player.getDiamond());
        assertEquals(2, player.getVipLevel());
        assertEquals(1000L, player.getCreateTime());
        assertEquals(2000L, player.getLastLoginTime());
        assertEquals("avatar", player.getAvatarUrl());
        assertNotNull(player.getName());
        assertNotNull(new Player("u", "p", "e"));
    }
}
