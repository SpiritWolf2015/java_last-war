package com.gzc.just.play.last.war.centralserver.repository;

import com.gzc.just.play.last.war.centralserver.model.Player;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PlayerRepository extends JpaRepository<Player, Long> {
    
    Optional<Player> findByUsername(String username);
    
    Optional<Player> findByEmail(String email);
    
    @Query("SELECT COUNT(p) > 0 FROM Player p WHERE p.username = :username")
    boolean existsByUsername(@Param("username") String username);
    
    @Query("SELECT COUNT(p) > 0 FROM Player p WHERE p.email = :email")
    boolean existsByEmail(@Param("email") String email);
    
    Optional<Player> findByUsernameAndPassword(String username, String password);
}