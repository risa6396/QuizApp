package com.quiz.service;

import com.quiz.dto.UserDTO;
import com.quiz.exception.DuplicateUsernameException;
import com.quiz.exception.InvalidCredentialsException;
import com.quiz.model.User;
import com.quiz.model.UserRole;
import com.quiz.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Deliberately minimal auth: username + BCrypt-hashed password, no sessions
 * or tokens — the client just holds the returned userId/role in
 * sessionStorage for the rest of the visit (see assets/common.js). This
 * fits a classroom-quiz tool; swap in Spring Security + JWT/OAuth if this
 * ever needs to be internet-facing with real account security guarantees.
 */
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public UserDTO register(String username, String rawPassword, UserRole role) {
        if (userRepository.findByUsername(username).isPresent()) {
            throw new DuplicateUsernameException("Username \"" + username + "\" is already taken.");
        }
        User user = User.builder()
                .username(username)
                .passwordHash(passwordEncoder.encode(rawPassword))
                .role(role)
                .build();
        userRepository.save(user);
        return new UserDTO(user.getId(), user.getUsername(), user.getRole());
    }

    @Transactional(readOnly = true)
    public UserDTO login(String username, String rawPassword) {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new InvalidCredentialsException("Incorrect username or password."));
        if (user.getPasswordHash() == null || !passwordEncoder.matches(rawPassword, user.getPasswordHash())) {
            throw new InvalidCredentialsException("Incorrect username or password.");
        }
        return new UserDTO(user.getId(), user.getUsername(), user.getRole());
    }
}
