package com.jalsetu.auth;

import com.jalsetu.common.Enums.RoleName;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

public class AuthDtos {

    @Data
    public static class RegisterRequest {
        @NotBlank(message = "Full name is required")
        @Size(max = 120)
        private String fullName;

        @NotBlank(message = "Email is required")
        @Email(message = "Valid email is required")
        private String email;

        @Size(max = 30)
        private String phone;

        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 100, message = "Password must be at least 8 characters")
        private String password;

        private RoleName role = RoleName.CITIZEN;
    }

    @Data
    public static class LoginRequest {
        @NotBlank(message = "Email is required")
        @Email(message = "Valid email is required")
        private String email;

        @NotBlank(message = "Password is required")
        private String password;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AuthResponse {
        private String accessToken;
        private String tokenType;
        private UserProfileResponse user;
    }

    @Data
    public static class ForgotPasswordRequest {
        @NotBlank(message = "Email is required")
        @Email(message = "Valid email is required")
        private String email;
    }

    @Data
    public static class ResetPasswordRequest {
        @NotBlank(message = "Reset token is required")
        private String token;

        @NotBlank(message = "New password is required")
        @Size(min = 8, max = 100, message = "Password must be at least 8 characters")
        private String newPassword;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UserProfileResponse {
        private Long id;
        private String fullName;
        private String email;
        private String phone;
        private RoleName role;
        private Boolean active;
        private Instant createdAt;

        public static UserProfileResponse from(User user) {
            return UserProfileResponse.builder()
                    .id(user.getId())
                    .fullName(user.getFullName())
                    .email(user.getEmail())
                    .phone(user.getPhone())
                    .role(user.getRole().getName())
                    .active(user.getActive())
                    .createdAt(user.getCreatedAt())
                    .build();
        }
    }

    @Data
    public static class UpdateProfileRequest {
        @NotBlank(message = "Full name is required")
        @Size(max = 120)
        private String fullName;

        @Size(max = 30)
        private String phone;
    }

    @Data
    public static class UpdateUserRoleRequest {
        @NotNull(message = "Role is required")
        private RoleName role;
    }

    @Data
    public static class UpdateUserStatusRequest {
        @NotNull(message = "Active flag is required")
        private Boolean active;
    }
}
