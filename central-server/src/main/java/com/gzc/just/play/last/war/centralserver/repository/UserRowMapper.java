package com.gzc.just.play.last.war.centralserver.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;

import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.centralserver.user.model.UserStatus;
import com.gzc.just.play.last.war.common.compat.RowMapper;

/** 用户行映射器。 */
public class UserRowMapper implements RowMapper<User> {
    @Override
    public User mapRow(ResultSet rs, int rowNum) throws SQLException {
        User user = new User();
        user.setUserId(rs.getLong("player_id"));
        user.setUsername(rs.getString("username"));
        user.setPasswordHash(rs.getString("password_hash"));
        user.setSalt(rs.getString("salt"));
        user.setNickname(rs.getString("nickname"));
        user.setHeadId(rs.getInt("head_id"));
        user.setGender(rs.getInt("gender"));
        user.setLevel(rs.getInt("level"));
        user.setExp(rs.getLong("experience"));
        user.setGold(rs.getLong("gold"));
        user.setGems(rs.getLong("gems"));
        user.setPower(rs.getInt("power"));
        user.setMaxPower(rs.getLong("max_power"));

        String lastPowerTime = rs.getString("last_power_recover_time");
        if (lastPowerTime != null) {
            user.setLastPowerRecoverTime(LocalDateTime.parse(lastPowerTime));
        }

        long guildId = rs.getLong("guild_id");
        if (!rs.wasNull()) {
            user.setGuildId(guildId);
        }

        long mainCharId = rs.getLong("main_character_id");
        if (!rs.wasNull()) {
            user.setMainCharacterId(mainCharId);
        }

        user.setBattlePower(rs.getInt("battle_power"));
        user.setWinCount(rs.getInt("win_count"));
        user.setLoseCount(rs.getInt("lose_count"));
        user.setTotalBattleCount(rs.getInt("total_battle_count"));
        user.setTotalKills(rs.getInt("total_kills"));
        user.setTotalDeaths(rs.getInt("total_deaths"));
        user.setTotalAssists(rs.getInt("total_assists"));
        user.setTotalDestroyBuildings(rs.getInt("total_destroy_buildings"));
        user.setTotalLastHits(rs.getInt("total_last_hits"));
        user.setTotalDiamondUsed(rs.getLong("total_diamond_used"));
        user.setTotalGoldUsed(rs.getLong("total_gold_used"));
        user.setRankScore(rs.getInt("rank_score"));
        user.setRankTier(rs.getInt("rank_tier"));

        user.setStatus(UserStatus.valueOf(rs.getString("status")));

        String lastLogin = rs.getString("last_login_time");
        if (lastLogin != null) {
            user.setLastLoginTime(LocalDateTime.parse(lastLogin));
        }

        String lastLogout = rs.getString("last_logout_time");
        if (lastLogout != null) {
            user.setLastLogoutTime(LocalDateTime.parse(lastLogout));
        }

        String createTime = rs.getString("create_time");
        if (createTime != null) {
            user.setCreateTime(LocalDateTime.parse(createTime));
        }

        String updateTime = rs.getString("update_time");
        if (updateTime != null) {
            user.setUpdateTime(LocalDateTime.parse(updateTime));
        }

        user.setIsVip(rs.getBoolean("is_vip"));
        user.setVipLevel(rs.getInt("vip_level"));

        String vipExpire = rs.getString("vip_expire_time");
        if (vipExpire != null) {
            user.setVipExpireTime(LocalDateTime.parse(vipExpire));
        }

        user.setRemarks(rs.getString("remarks"));
        user.setIsOnline(rs.getBoolean("is_online"));

        return user;
    }
}
