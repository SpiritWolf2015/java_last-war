package com.gzc.just.play.last.war.centralserver.repository;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.gzc.just.play.last.war.centralserver.user.model.User;
import com.gzc.just.play.last.war.centralserver.user.repository.UserRepository;
import com.gzc.just.play.last.war.common.layer.process.ProcessDao;

public class JpaStatusRepository implements StatusRepository, ProcessDao {

    private final UserRepository userRepository;

    public JpaStatusRepository(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public User save(User user) {
        return userRepository.save(user);
    }

    @Override
    public Optional<User> findById(Long id) {
        return userRepository.findById(id);
    }

    @Override
    public Optional<User> findByUsername(String username) {
        return userRepository.findByUsername(username);
    }

    @Override
    public void deleteById(Long id) {
        userRepository.deleteById(id);
    }

    @Override
    public boolean existsById(Long id) {
        return userRepository.existsById(id);
    }

    @Override
    public List<String> findAllNicknames() {
        List<String> nicknames = new ArrayList<>();
        for (User user : userRepository.findAll()) {
            if (user.getNickname() != null && !user.getNickname().isEmpty()) {
                nicknames.add(user.getNickname());
            }
        }
        return nicknames;
    }
}
