package com.connectly.user;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByUsernameIgnoreCase(String username);

    /** Text search on usernames; Spring Data escapes % and _ in the text. */
    List<User> findByUsernameContainingIgnoreCaseOrderByUsername(String text, Pageable pageable);
}
