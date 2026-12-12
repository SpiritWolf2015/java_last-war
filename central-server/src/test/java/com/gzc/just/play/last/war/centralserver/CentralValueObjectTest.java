package com.gzc.just.play.last.war.centralserver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.battle.model.BattleResult;
import com.gzc.just.play.last.war.centralserver.battle.model.BattleRoom;
import com.gzc.just.play.last.war.centralserver.battle.model.BattleStatus;
import com.gzc.just.play.last.war.centralserver.character.model.Character;
import com.gzc.just.play.last.war.centralserver.guild.model.Guild;
import com.gzc.just.play.last.war.centralserver.guild.model.GuildMember;
import com.gzc.just.play.last.war.centralserver.guild.model.Role;
import com.gzc.just.play.last.war.centralserver.inventory.model.Inventory;
import com.gzc.just.play.last.war.centralserver.inventory.model.Item;
import com.gzc.just.play.last.war.centralserver.inventory.model.ItemStack;
import com.gzc.just.play.last.war.centralserver.leaderboard.LeaderboardEntry;
import com.gzc.just.play.last.war.centralserver.leaderboard.LeaderboardType;
import com.gzc.just.play.last.war.centralserver.match.mgr.TeamStartMatchResult;
import com.gzc.just.play.last.war.centralserver.matchmaking.MatchRequestRatingComparator;
import com.gzc.just.play.last.war.centralserver.matchmaking.MatchResult;
import com.gzc.just.play.last.war.centralserver.matchmaking.MatchmakingRequest;
import com.gzc.just.play.last.war.centralserver.matchmaking.Status;
import com.gzc.just.play.last.war.centralserver.service.RankEntryComparator;
import com.gzc.just.play.last.war.centralserver.team.InvitationStatus;
import com.gzc.just.play.last.war.centralserver.team.Team;
import com.gzc.just.play.last.war.centralserver.team.TeamInvitation;
import com.gzc.just.play.last.war.centralserver.team.TeamMember;
import com.gzc.just.play.last.war.centralserver.team.TeamRole;

/** central 侧值对象 / 枚举 / 模型 / 比较器的定向单测（场景 C1.1）。 */
class CentralValueObjectTest {

    /** 队伍与成员 / 邀请的全部行为。 */
    @Test
    void shouldCoverTeamValueObjects() {
        Team team = new Team(1L, "alpha", 100L, "leader");
        assertEquals(1L, team.getTeamId());
        assertEquals("alpha", team.getTeamName());
        assertEquals(100L, team.getLeaderId());
        assertTrue(team.getCreationTime() > 0);
        assertEquals(1, team.getMemberCount());
        assertEquals(TeamRole.LEADER, team.getPlayerRole(100L));
        assertTrue(team.isMember(100L));
        assertFalse(team.isFull());

        assertTrue(team.addMember(101L, "mate", TeamRole.MEMBER));
        assertFalse(team.addMember(101L, "mate", TeamRole.MEMBER));
        assertEquals(2, team.getMembers().size());
        assertNotNull(team.getMember(101L));
        assertTrue(team.changeMemberRole(101L, TeamRole.VICE_LEADER));
        assertEquals(TeamRole.VICE_LEADER, team.getPlayerRole(101L));
        assertTrue(team.transferLeadership(101L));
        assertEquals(101L, team.getLeaderId());
        team.addExperience(500);
        assertTrue(team.getTotalExperience() > 0);
        team.setTeamName("beta");
        team.setDescription("desc");
        team.setMaxMembers(2);
        team.setOpen(false);
        assertEquals("beta", team.getTeamName());
        assertEquals("desc", team.getDescription());
        assertEquals(2, team.getMaxMembers());
        assertFalse(team.isOpen());
        assertTrue(team.isFull());
        assertTrue(team.removeMember(100L));
        assertFalse(team.removeMember(999L));
        assertNotNull(team.toString());
        assertNotNull(new TeamMember(7L, "m", TeamRole.MEMBER));
        assertEquals("队长", TeamRole.LEADER.getDisplayName());
        assertEquals(5, InvitationStatus.values().length);

        TeamInvitation invitation = new TeamInvitation(1L, 1L, 100L, 101L);
        assertFalse(invitation.isExpired());
        assertEquals(InvitationStatus.PENDING, invitation.getStatus());
        assertEquals(1L, invitation.getInvitationId());
        assertEquals(1L, invitation.getTeamId());
        assertEquals(100L, invitation.getInviterId());
        assertEquals(101L, invitation.getInviteeId());
        assertTrue(invitation.getCreationTime() > 0);
        assertTrue(invitation.getExpirationTime() > invitation.getCreationTime());
        assertTrue(invitation.getRemainingTime() > 0);
        assertTrue(invitation.accept());
        assertEquals(InvitationStatus.ACCEPTED, invitation.getStatus());
        assertFalse(invitation.accept());
        assertNotNull(invitation.toString());

        TeamInvitation rejected = new TeamInvitation(2L, 1L, 100L, 102L);
        assertTrue(rejected.reject());
        assertFalse(rejected.cancel());
    }

    /** 排行榜条目与类型枚举。 */
    @Test
    void shouldCoverLeaderboardValueObjects() {
        LeaderboardEntry entry = new LeaderboardEntry(1L, "neo", 100L);
        assertEquals(1L, entry.getPlayerId());
        assertEquals("neo", entry.getPlayerName());
        assertEquals(100L, entry.getScore());
        entry.setScore(200L);
        entry.addScore(50L);
        entry.setRank(3);
        entry.addWin();
        entry.addLoss();
        entry.addKills(5);
        entry.addDeaths(2);
        assertEquals(250L, entry.getScore());
        assertEquals(3, entry.getRank());
        assertEquals(1, entry.getWins());
        assertEquals(1, entry.getLosses());
        assertEquals(5, entry.getKills());
        assertEquals(2, entry.getDeaths());
        assertTrue(entry.getWinRate() > 0);
        assertTrue(entry.getKDA() > 0);
        assertTrue(entry.getLastUpdateTime() > 0);
        assertNotNull(entry.toString());
        assertTrue(entry.compareTo(new LeaderboardEntry(2L, "other", 10L)) < 0);
        for (LeaderboardType type : LeaderboardType.values()) {
            assertNotNull(type.getDisplayName());
        }
    }

    /** 战斗房间 / 结算结果与状态枚举。 */
    @Test
    void shouldCoverBattleModel() {
        BattleRoom room = new BattleRoom();
        room.setId(1L);
        room.setBattleId(2L);
        room.setStatus(BattleStatus.WAITING);
        room.setMaxPlayers(10);
        room.setCurrentPlayers(3);
        room.setRoomId(4L);
        room.setCreatorId(5L);
        room.setRoomName("room");
        room.setCreateTime(6L);
        // getRoomId / getCreatorId 分别复用 id / battleId 字段；getRoomName 与 getCreateTime 忽略 setter。
        assertEquals(4L, room.getId());
        assertEquals(5L, room.getBattleId());
        assertEquals(BattleStatus.WAITING, room.getStatus());
        assertEquals(10, room.getMaxPlayers());
        assertEquals(3, room.getCurrentPlayers());
        assertEquals(4L, room.getRoomId());
        assertEquals(5L, room.getCreatorId());
        assertEquals("Battle_4", room.getRoomName());
        assertTrue(room.getCreateTime() > 0);
        assertEquals(10, new BattleRoom(7L, 10).getMaxPlayers());

        BattleResult result = new BattleResult();
        result.setWinnerId(1L);
        result.setWinnerScore(10);
        result.setLoserScore(5);
        result.setBattleDuration(100L);
        assertEquals(1L, result.getWinnerId());
        assertEquals(10, result.getWinnerScore());
        assertEquals(5, result.getLoserScore());
        assertEquals(100L, result.getBattleDuration());
        assertNotNull(result.toString());
        assertNotNull(new BattleResult(2L, 20, 10, 200L));
        assertEquals(4, com.gzc.just.play.last.war.centralserver.battle.BattleResult.values().length);
    }

    /** 匹配请求、结果、状态与比较器。 */
    @Test
    void shouldCoverMatchmakingValues() {
        MatchmakingRequest first = new MatchmakingRequest(1L, 100L, "neo", 10, 1200);
        assertFalse(first.isExpired());
        assertTrue(first.getWaitingTime() >= 0);
        assertEquals(1L, first.getRequestId());
        assertEquals(100L, first.getPlayerId());
        assertEquals("neo", first.getPlayerName());
        assertEquals(10, first.getPlayerLevel());
        assertEquals(1200, first.getRating());
        assertTrue(first.getRequestTime() > 0);
        assertEquals(Status.WAITING, first.getStatus());
        first.setSearchRadius(50);
        assertEquals(50, first.getSearchRadius());
        assertNotNull(first.toString());

        MatchmakingRequest second = new MatchmakingRequest(2L, 101L, "other", 10, 1250);
        assertTrue(first.canMatchWith(second));
        assertTrue(first.markMatched());
        assertFalse(first.markMatched());
        assertTrue(first.markConfirmed());
        assertNotNull(new MatchResult(first, second));
        assertEquals(5, Status.values().length);
        assertTrue(new MatchRequestRatingComparator().compare(first, second) > 0);
        assertTrue(first.cancel() || first.getStatus() == Status.CONFIRMED);
    }

    /** 公会模型与角色枚举。 */
    @Test
    void shouldCoverGuildModels() {
        Guild guild = new Guild();
        guild.setId(1L);
        guild.setName("guild");
        guild.setDescription("desc");
        guild.setLeaderId(2L);
        guild.setLevel(3);
        guild.setExp(400);
        guild.setMemberCount(5);
        guild.setMaxMembers(20);
        assertEquals(1L, guild.getId());
        assertEquals("guild", guild.getName());
        assertEquals("desc", guild.getDescription());
        assertEquals(2L, guild.getLeaderId());
        assertEquals(3, guild.getLevel());
        assertEquals(400, guild.getExp());
        assertEquals(5, guild.getMemberCount());
        assertEquals(20, guild.getMaxMembers());
        assertNotNull(guild.toString());

        GuildMember member = new GuildMember(1L, 2L, Role.MEMBER);
        assertEquals(1L, member.getGuildId());
        assertEquals(2L, member.getPlayerId());
        assertEquals(Role.MEMBER, member.getRole());
        member.setPlayerName("neo");
        member.setLevel(4);
        member.setContribution(10);
        assertEquals("neo", member.getPlayerName());
        assertEquals(4, member.getLevel());
        assertEquals(10, member.getContribution());
        assertNotNull(member.toString());
        assertNotNull(Role.values());
    }

    /** 背包与道具模型。 */
    @Test
    void shouldCoverInventoryModels() {
        Item item = new Item();
        item.setId(1L);
        item.setName("sword");
        item.setDescription("desc");
        item.setType("weapon");
        item.setMaxStack(10);
        item.setStackable(true);
        item.setUsable(true);
        item.setTradable(false);
        item.setSellPrice(100);
        assertTrue(item.isStackable());
        assertTrue(item.isUsable());
        assertFalse(item.isTradable());
        assertEquals("sword", item.getName());
        assertEquals(100, item.getSellPrice());
        assertNotNull(item.toString());

        Inventory inventory = new Inventory();
        inventory.setPlayerId(1L);
        inventory.setMaxSlots(30);
        inventory.setUsedSlots(5);
        inventory.setCreateTime(100L);
        assertEquals(1L, inventory.getPlayerId());
        assertEquals(30, inventory.getMaxSlots());
        assertEquals(5, inventory.getUsedSlots());
        assertNotNull(inventory.toString());

        ItemStack stack = new ItemStack();
        stack.setInventoryId(1L);
        stack.setItemId(2L);
        stack.setQuantity(3);
        stack.setCreateTime(100L);
        stack.setItem(item);
        assertEquals(3, stack.getQuantity());
        assertEquals(item, stack.getItem());
        assertNotNull(stack.toString());
    }

    /** 角色实体的经验 / 属性 / 战力与生命周期回调。 */
    @Test
    void shouldCoverCharacter() {
        Character character = new Character();
        character.setCharacterId(1L);
        character.setUserId(2L);
        character.setCharacterName("neo");
        character.setCharacterClass(1);
        character.setLevel(5);
        character.addExp(100);
        character.addStat("attack", 10);
        character.calculateBattlePower();
        character.preUpdate();
        character.prePersist();
        assertEquals("neo", character.getCharacterName());
        assertEquals(1L, character.getCharacterId());
        assertNotNull(character.toString());
    }

    /** 剩余小枚举与比较器。 */
    @Test
    void shouldCoverSmallEnumsAndComparators() {
        assertNotNull(TeamStartMatchResult.values());
        RankEntryComparator comparator = new RankEntryComparator();
        assertTrue(comparator.compare(Map.entry(1L, 10), Map.entry(2L, 20)) < 0);
    }
}
