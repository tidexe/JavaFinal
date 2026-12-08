package com.library.security;

import com.library.entity.enums.Role;

public record UserPrincipal(Long id, String username, Role role) {
}
