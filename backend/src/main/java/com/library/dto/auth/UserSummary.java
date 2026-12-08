package com.library.dto.auth;

import com.library.entity.enums.Role;

public record UserSummary(Long id, String username, Role role) {
}
