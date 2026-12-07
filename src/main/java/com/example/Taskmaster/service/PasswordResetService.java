package com.example.Taskmaster.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.example.Taskmaster.model.PasswordResetToken;
import com.example.Taskmaster.model.User;
import com.example.Taskmaster.repository.PasswordResetTokenRepository;
import com.example.Taskmaster.repository.UserRepository;
import lombok.NoArgsConstructor;

@Service
public class PasswordResetService {
    
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Autowired
    public PasswordResetService(PasswordResetTokenRepository passwordResetTokenRepository, UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public PasswordResetToken createTokenForUser(User user) {
        passwordResetTokenRepository.deleteByUser(user);
        passwordResetTokenRepository.flush(); // ensures delete runs before insert of new row

        PasswordResetToken resetToken = new PasswordResetToken();
        resetToken.setToken(UUID.randomUUID());
        resetToken.setUser(user);
        resetToken.setExpiryDate(LocalDateTime.now().plusMinutes(30));
        return passwordResetTokenRepository.save(resetToken);
    }

    @Transactional
    public Optional<PasswordResetToken> validateToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return Optional.empty();
        }
        UUID uuid;
        try {
            uuid = UUID.fromString(rawToken.trim());
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }

        return passwordResetTokenRepository.findByToken(uuid).filter(t -> {
            if (t.isExpired()) {
                passwordResetTokenRepository.delete(t);
                return false;
            }
            return true;
        });
    }

    @Transactional
    public boolean resetPassword(String rawToken, String newPassword) {
        Optional<PasswordResetToken> tokenOpt = validateToken(rawToken);
        if (tokenOpt.isEmpty()) {
            return false;
        }
        User user = tokenOpt.get().getUser();
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);

        passwordResetTokenRepository.deleteByUser(user); // single-use: invalidate immediately
        return true;
    }
}
