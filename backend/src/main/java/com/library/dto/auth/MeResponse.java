package com.library.dto.auth;

import com.library.entity.enums.Role;

public record MeResponse(Long id, String username, Role role, ReaderInfo reader) {
}
