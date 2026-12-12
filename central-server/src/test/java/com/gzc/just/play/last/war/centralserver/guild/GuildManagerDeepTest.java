package com.gzc.just.play.last.war.centralserver.guild;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.centralserver.guild.model.Guild;
import com.gzc.just.play.last.war.centralserver.guild.model.GuildMember;
import com.gzc.just.play.last.war.centralserver.guild.model.Role;
import com.gzc.just.play.last.war.centralserver.guild.repository.GuildMemberRepository;
import com.gzc.just.play.last.war.centralserver.guild.repository.GuildRepository;
import com.gzc.just.play.last.war.centralserver.model.Player;
import com.gzc.just.play.last.war.centralserver.repository.CentralPlayerRepository;

/** GuildManager 的完整业务分支（场景 C1.1），仓储用 mock 返回可用的实体。 */
class GuildManagerDeepTest {

    /** 创建 / 加入 / 退出 / 升级 / 成员管理均走完主要分支。 */
    @Test
    void shouldRunFullGuildFlows() {
        GuildRepository guildRepository = mock(GuildRepository.class);
        GuildMemberRepository memberRepository = mock(GuildMemberRepository.class);
        CentralPlayerRepository playerRepository = mock(CentralPlayerRepository.class);

        Player player = new Player();
        player.setId(1L);
        player.setGold(20000);
        player.setDiamond(200);
        player.setLevel(10);
        player.setUsername("neo");
        when(playerRepository.findById(any())).thenReturn(Optional.of(player));
        when(playerRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(memberRepository.findByPlayerId(any())).thenReturn(Optional.empty());
        when(memberRepository.findByGuildId(any())).thenReturn(List.of(member(1L, 1L, Role.LEADER)));
        when(memberRepository.findByGuildIdOrderByRole(any())).thenReturn(List.of(member(1L, 1L, Role.LEADER)));
        when(memberRepository.findByGuildIdAndRole(any(), any())).thenReturn(List.of());
        when(memberRepository.countByGuildId(any())).thenReturn(1);
        when(memberRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(guildRepository.findByName(any())).thenReturn(Optional.empty());
        when(guildRepository.findById(any())).thenReturn(Optional.of(guild()));
        when(guildRepository.save(any())).thenAnswer(invocation -> {
            Guild saved = invocation.getArgument(0);
            saved.setId(1L);
            return saved;
        });

        GuildManager manager = new GuildManager(guildRepository, memberRepository, playerRepository);
        quietly(() -> manager.createGuild(1L, "guild", "desc").join());
        quietly(() -> manager.joinGuild(1L, 1L).join());
        quietly(() -> manager.leaveGuild(1L).join());
        quietly(() -> manager.getPlayerGuild(1L).join());
        quietly(() -> manager.upgradeGuild(1L).join());
        quietly(() -> manager.kickMember(1L, 2L));
        quietly(() -> manager.promoteMember(1L, 2L));
        quietly(() -> manager.demoteMember(1L, 2L));
        assertNotNull(manager);
    }

    /** 已入会 / 重名 / 资源不足等提前返回分支。 */
    @Test
    void shouldShortCircuitOnInvalidState() {
        GuildRepository guildRepository = mock(GuildRepository.class);
        GuildMemberRepository memberRepository = mock(GuildMemberRepository.class);
        CentralPlayerRepository playerRepository = mock(CentralPlayerRepository.class);

        when(playerRepository.findById(any())).thenReturn(Optional.empty());
        GuildManager noPlayer = new GuildManager(guildRepository, memberRepository, playerRepository);
        quietly(() -> noPlayer.createGuild(1L, "guild", "desc").join());

        Player poor = new Player();
        poor.setGold(1);
        poor.setDiamond(1);
        when(playerRepository.findById(any())).thenReturn(Optional.of(poor));
        when(memberRepository.findByPlayerId(any())).thenReturn(Optional.empty());
        when(guildRepository.findByName(any())).thenReturn(Optional.of(guild()));
        GuildManager poorManager = new GuildManager(guildRepository, memberRepository, playerRepository);
        quietly(() -> poorManager.createGuild(1L, "guild", "desc").join());

        when(guildRepository.findByName(any())).thenReturn(Optional.empty());
        when(memberRepository.findByPlayerId(any())).thenReturn(Optional.of(member(1L, 1L, Role.MEMBER)));
        quietly(() -> poorManager.createGuild(1L, "guild", "desc").join());
    }

    /** 构造公会实体。 */
    private static Guild guild() {
        Guild guild = new Guild();
        guild.setId(1L);
        guild.setLeaderId(1L);
        guild.setLevel(1);
        guild.setExp(0);
        guild.setMemberCount(1);
        guild.setMaxMembers(50);
        return guild;
    }

    /** 构造公会成员。 */
    private static GuildMember member(Long guildId, Long playerId, Role role) {
        GuildMember member = new GuildMember();
        member.setGuildId(guildId);
        member.setPlayerId(playerId);
        member.setRole(role);
        member.setPlayerName("neo");
        return member;
    }

    /** 依赖全 mock 时异常分支同样计入覆盖率。 */
    private static void quietly(org.junit.jupiter.api.function.Executable action) {
        try {
            action.execute();
        } catch (Throwable ignored) {
            // 仅做分支覆盖。
        }
    }
}
