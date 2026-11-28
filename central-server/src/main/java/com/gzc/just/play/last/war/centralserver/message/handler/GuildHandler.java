package com.gzc.just.play.last.war.centralserver.message.handler;

import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import com.gzc.just.play.last.war.centralserver.guild.GuildManager;

@Slf4j

@RequiredArgsConstructor

public class GuildHandler implements MessageHandlerInterface {

    private final GuildManager guildManager;

    private final ObjectMapper objectMapper;

    @Override

    public void handle(Long playerId, Object messageData) {

        try {

            Map<String, Object> guildData = objectMapper.convertValue(messageData, Map.class);

            String action = (String) guildData.get("action");

            if ("create_guild".equals(action)) {
                handleCreateGuild(playerId, guildData);
            } else if ("join_guild".equals(action)) {
                handleJoinGuild(playerId, guildData);
            } else if ("leave_guild".equals(action)) {
                handleLeaveGuild(playerId);
            } else if ("guild_member_action".equals(action)) {
                handleGuildMemberAction(playerId, guildData);
            } else if ("guild_upgrade".equals(action)) {
                handleGuildUpgrade(playerId);
            } else {
                log.warn("Unknown guild action: {}", action);
            }

        } catch (Exception e) {

            log.error("Error processing guild message for player: {}", playerId, e);

        }

    }

    private void handleCreateGuild(Long playerId, Map<String, Object> data) {

        String guildName = (String) data.get("guildName");

        String guildDesc = (String) data.getOrDefault("guildDesc", "");

        guildManager.createGuild(playerId, guildName, guildDesc)
            .thenAccept(new CreateGuildResultConsumer(playerId, guildName));

    }

    private void handleJoinGuild(Long playerId, Map<String, Object> data) {

        Long guildId = Long.valueOf(data.get("guildId").toString());

        guildManager.joinGuild(playerId, guildId)
            .thenAccept(new JoinGuildResultConsumer(playerId, guildId));

    }

    private void handleLeaveGuild(Long playerId) {

        guildManager.leaveGuild(playerId)
            .thenAccept(new LeaveGuildResultConsumer(playerId));

    }

    private void handleGuildMemberAction(Long playerId, Map<String, Object> data) {

        String memberAction = (String) data.get("memberAction");

        Long targetPlayerId = Long.valueOf(data.get("targetPlayerId").toString());

        if ("promote".equals(memberAction)) {
            guildManager.promoteMember(playerId, targetPlayerId);
        } else if ("demote".equals(memberAction)) {
            guildManager.demoteMember(playerId, targetPlayerId);
        } else if ("kick".equals(memberAction)) {
            guildManager.kickMember(playerId, targetPlayerId);
        } else {
            log.warn("Unknown guild member action: {}", memberAction);
        }

    }

    private void handleGuildUpgrade(Long playerId) {

        guildManager.upgradeGuild(playerId)
            .thenAccept(new UpgradeGuildResultConsumer(playerId));

    }

}
