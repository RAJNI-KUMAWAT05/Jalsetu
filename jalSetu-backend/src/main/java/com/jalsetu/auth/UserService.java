package com.jalsetu.auth;

import com.jalsetu.auth.AuthDtos.*;
import com.jalsetu.common.Enums.RoleName;
import com.jalsetu.common.PageResponse;
import com.jalsetu.common.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final SecurityUtils securityUtils;

    public UserProfileResponse getMyProfile() {
        return UserProfileResponse.from(securityUtils.getCurrentUser());
    }

    @Transactional
    public UserProfileResponse updateMyProfile(UpdateProfileRequest request) {
        User user = securityUtils.getCurrentUser();
        user.setFullName(request.getFullName().trim());
        user.setPhone(request.getPhone());
        return UserProfileResponse.from(userRepository.save(user));
    }

    public PageResponse<UserProfileResponse> listUsers(RoleName role, String search, Pageable pageable) {
        String cleanSearch = (search != null && !search.isBlank()) ? search.trim() : null;
        Page<UserProfileResponse> page = userRepository.searchUsers(role, cleanSearch, pageable)
                .map(UserProfileResponse::from);
        return PageResponse.from(page);
    }

    public List<UserProfileResponse> listFieldOfficers() {
        return userRepository.findByRoleNameAndActiveTrue(RoleName.FIELD_OFFICER).stream()
                .map(UserProfileResponse::from)
                .toList();
    }

    @Transactional
    public UserProfileResponse updateUserRole(Long userId, UpdateUserRoleRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Role role = roleRepository.findByName(request.getRole())
                .orElseThrow(() -> new ResourceNotFoundException("Role not found: " + request.getRole()));
        user.setRole(role);
        return UserProfileResponse.from(userRepository.save(user));
    }

    @Transactional
    public UserProfileResponse updateUserStatus(Long userId, UpdateUserStatusRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        user.setActive(request.getActive());
        return UserProfileResponse.from(userRepository.save(user));
    }
}
