package com.library.service;

import com.library.dto.auth.LoginRequest;
import com.library.dto.auth.LoginResponse;
import com.library.dto.auth.MeResponse;
import com.library.dto.auth.RegisterRequest;
import com.library.dto.auth.RegisterResponse;

public interface AuthService {

    LoginResponse login(LoginRequest request, String clientIp);

    RegisterResponse register(RegisterRequest request, String clientIp);

    MeResponse me();
}
