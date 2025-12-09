package com.gzc.just.play.last.war.common.auth;

import java.time.Duration;

/**
 * Service abstraction for sharing temporary Gate login tokens between the balance server
 * (which issues the token) and the gate server (which validates the token once the
 * client connects). Implementations must be multi-process safe because every server
 * runs as an independent Spring Boot application.
 */
public interface GateTokenService {

    /**
     * Persist a freshly generated token for the given username. Implementations should
     * override any existing token for that username and start/refresh the TTL window.
     */
    void storeToken(String username, String token, Duration ttl);

    /**
     * Validate that the provided token matches the stored value for the username and
     * bind the token to the supplied Netty session id. Returns {@code true} if the
     * validation succeeded and the session binding took effect.
     */
    boolean validateAndBindSession(String username, String token, long sessionId);

    /**
     * Release any token/session association for the specified Netty session. This is
     * invoked when the gate connection closes so a user can reconnect within the
     * remaining TTL window using the same token.
     */
    void releaseSession(long sessionId);

    /**
     * Forcefully invalidate the token for a username (e.g. after a successful login
     * or when the balance server wants to drop outstanding tokens).
     */
    void invalidateToken(String username);
}
