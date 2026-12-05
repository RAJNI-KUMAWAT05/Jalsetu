package com.jalsetu.auth;

import com.jalsetu.auth.AuthDtos.*;
import com.jalsetu.common.BadRequestException;
import com.jalsetu.common.Enums.RoleName;
import com.jalsetu.common.ResourceNotFoundException;
import com.jalsetu.common.Enums.NotificationType;
import com.jalsetu.notification.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.HexFormat;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final NotificationService notificationService;

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByEmailIgnoreCase(request.getEmail())) {
            throw new BadRequestException("An account with this email already exists");
        }

        RoleName requestedRole = request.getRole() != null ? request.getRole() : RoleName.CITIZEN;
        if (requestedRole != RoleName.CITIZEN) {
            throw new com.jalsetu.common.ForbiddenException("Self-registration is only permitted for CITIZEN accounts");
        }
        Role role = roleRepository.findByName(RoleName.CITIZEN)
                .orElseThrow(() -> new ResourceNotFoundException("Role not found: " + RoleName.CITIZEN));

        User user = User.builder()
                .fullName(request.getFullName().trim())
                .email(request.getEmail().trim().toLowerCase())
                .phone(request.getPhone())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .role(role)
                .active(true)
                .build();

        user = userRepository.save(user);
        notificationService.notifyAdmins("New user registered", user.getFullName() + " registered as a citizen.",
                NotificationType.USER_REGISTERED, "USER", user.getId());
        String token = jwtService.generateToken(user);
        return AuthResponse.builder()
                .accessToken(token)
                .tokenType("Bearer")
                .user(UserProfileResponse.from(user))
                .build();
    }

    public AuthResponse login(LoginRequest request) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.getEmail().trim().toLowerCase(), request.getPassword())
        );

        User user = userRepository.findByEmailIgnoreCase(request.getEmail().trim())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (!Boolean.TRUE.equals(user.getActive())) {
            throw new BadRequestException("Account is deactivated. Please contact an administrator.");
        }

        String token = jwtService.generateToken(user);
        return AuthResponse.builder()
                .accessToken(token)
                .tokenType("Bearer")
                .user(UserProfileResponse.from(user))
                .build();
    }

    @Transactional
    public void logout(String bearerToken) {
        if (bearerToken != null && bearerToken.startsWith("Bearer ")) {
            String token = bearerToken.substring(7).trim();
            if (jwtService.isTokenValid(token)) {
                jwtService.invalidateToken(token);
            }
        }
    }

    @Transactional
    public Map<String, String> forgotPassword(ForgotPasswordRequest request) {
        // Do not create unusable tokens or claim that a message was delivered. This deployment
        // has no configured mail provider; keep the response independent of account existence.
        return Map.of("message", "Email delivery is not configured. Contact a system administrator to reset your password.");
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        String tokenHash = hashResetToken(request.getToken());
        PasswordResetToken resetToken = passwordResetTokenRepository.findByToken(tokenHash)
                // Accept pre-hash records until they expire so already-issued links remain usable.
                .or(() -> passwordResetTokenRepository.findByToken(request.getToken()))
                .orElseThrow(() -> new BadRequestException("Invalid or expired password reset token"));

        if (Boolean.TRUE.equals(resetToken.getUsed()) || resetToken.getExpiresAt().isBefore(Instant.now())) {
            throw new BadRequestException("Invalid or expired password reset token");
        }

        User user = resetToken.getUser();
        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);

        resetToken.setToken(tokenHash);
        resetToken.setUsed(true);
        passwordResetTokenRepository.save(resetToken);
    }

    private String hashResetToken(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }
}
