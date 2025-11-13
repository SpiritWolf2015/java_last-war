package com.gzc.just.play.last.war.common.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.UnsupportedJwtException;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * JWTä»¤çå·¥å·ç±?
 * æä¾JWTä»¤çççæãéªè¯åè§£æåè½
 */
@Component
public class JwtTokenUtil {
    private static final Logger log = LoggerFactory.getLogger(JwtTokenUtil.class);
    
    @Value("${auth.token.secret:last-war-jwt-secret-key}")
    private String secret;
    
    @Value("${auth.token.expire:86400}")
    private Long expiration;
    
    private SecretKey getSigningKey() {
        byte[] keyBytes = secret.getBytes();
        return Keys.hmacShaKeyFor(keyBytes);
    }
    
    /**
     * çæJWTä»¤ç
     * 
     * @param claims å£°æ
     * @param subject ä¸»é¢
     * @return JWTä»¤ç
     */
    public String generateToken(Map<String, Object> claims, String subject) {
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + expiration * 1000);
        
        return Jwts.builder()
                .setClaims(claims)
                .setSubject(subject)
                .setIssuedAt(now)
                .setExpiration(expiryDate)
                .signWith(getSigningKey(), SignatureAlgorithm.HS256)
                .compact();
    }
    
    /**
     * ä»ä»¤çä¸­è·åç¨æ·å?
     * 
     * @param token JWTä»¤ç
     * @return ç¨æ·å?
     */
    public String getUsernameFromToken(String token) {
        return getClaimFromToken(token, Claims::getSubject);
    }
    
    /**
     * ä»ä»¤çä¸­è·åè¿ææ¶é´
     * 
     * @param token JWTä»¤ç
     * @return è¿ææ¶é´
     */
    public Date getExpirationDateFromToken(String token) {
        return getClaimFromToken(token, Claims::getExpiration);
    }
    
    /**
     * éªè¯ä»¤ç
     * 
     * @param token JWTä»¤ç
     * @return æ¯å¦ææ
     */
    public boolean validateToken(String token) {
        try {
            Jwts.parserBuilder()
                    .setSigningKey(getSigningKey())
                    .build()
                    .parseClaimsJws(token);
            return true;
        } catch (SecurityException e) {
            log.error("Invalid JWT signature: {}", e.getMessage());
        } catch (MalformedJwtException e) {
            log.error("Invalid JWT token: {}", e.getMessage());
        } catch (ExpiredJwtException e) {
            log.error("Expired JWT token: {}", e.getMessage());
        } catch (UnsupportedJwtException e) {
            log.error("Unsupported JWT token: {}", e.getMessage());
        } catch (IllegalArgumentException e) {
            log.error("JWT claims string is empty: {}", e.getMessage());
        }
        return false;
    }
    
    /**
     * ä»ä»¤çä¸­è·åå£°æ
     * 
     * @param token JWTä»¤ç
     * @param claimsResolver å£°æè§£æå?
     * @return å£°æ
     */
    public <T> T getClaimFromToken(String token, Function<Claims, T> claimsResolver) {
        final Claims claims = getAllClaimsFromToken(token);
        return claimsResolver.apply(claims);
    }
    
    /**
     * ä»ä»¤çä¸­è·åææå£°æ?
     * 
     * @param token JWTä»¤ç
     * @return ææå£°æ?
     */
    private Claims getAllClaimsFromToken(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(getSigningKey())
                .build()
                .parseClaimsJws(token)
                .getBody();
    }
    
    /**
     * æ£æ¥ä»¤çæ¯å¦è¿æ?
     * 
     * @param token JWTä»¤ç
     * @return æ¯å¦è¿æ
     */
    public boolean isTokenExpired(String token) {
        try {
            Date expiration = getExpirationDateFromToken(token);
            return expiration.before(new Date());
        } catch (Exception e) {
            log.error("Error checking token expiration: {}", e.getMessage());
            return true; // å¦ææ æ³è§£æï¼è§ä¸ºè¿æ?
        }
    }
    
    /**
     * å·æ°ä»¤ç
     * 
     * @param token æ§ä»¤ç?
     * @return æ°ä»¤ç?
     */
    public String refreshToken(String token) {
        try {
            final Claims claims = getAllClaimsFromToken(token);
            
            // çææ°çä»¤çï¼ä¿çåæå£°æä½æ´æ°è¿ææ¶é´
            Date now = new Date();
            Date expiryDate = new Date(now.getTime() + expiration * 1000);
            
            return Jwts.builder()
                    .setClaims(claims)
                    .setIssuedAt(now)
                    .setExpiration(expiryDate)
                    .signWith(getSigningKey(), SignatureAlgorithm.HS256)
                    .compact();
        } catch (Exception e) {
            log.error("Error refreshing token: {}", e.getMessage());
            return null;
        }
    }
    
    /**
     * çæä¸´æ¶ä»¤çï¼ç¨äºéªè¯ï¼
     * 
     * @param userId ç¨æ·ID
     * @return ä¸´æ¶ä»¤ç
     */
    public String generateTempToken(String userId) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("userId", userId);
        claims.put("temp", true);
        claims.put("timestamp", System.currentTimeMillis());
        
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + 5 * 60 * 1000); // 5åéè¿æ
        
        return Jwts.builder()
                .setClaims(claims)
                .setSubject(userId)
                .setIssuedAt(now)
                .setExpiration(expiryDate)
                .signWith(getSigningKey(), SignatureAlgorithm.HS256)
                .compact();
    }
}
