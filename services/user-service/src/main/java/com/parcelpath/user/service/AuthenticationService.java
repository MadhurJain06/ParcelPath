package com.parcelpath.user.service;

import com.parcelpath.user.dto.AuthResponse;
import com.parcelpath.user.dto.AuthenticatedUser;
import com.parcelpath.user.dto.LoginRequest;
import com.parcelpath.user.dto.UserResponse;
import com.parcelpath.user.security.JwtService;
import com.parcelpath.user.security.UserPrincipal;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;

@Service
public class AuthenticationService {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    public AuthenticationService(AuthenticationManager authenticationManager, JwtService jwtService) {
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
    }

    public AuthResponse login(LoginRequest request) {
        if (request.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BadCredentialsException("Invalid credentials");
        }
        Authentication authentication = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(
                        request.universityId().strip(), request.password()));
        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        JwtService.IssuedToken issued = jwtService.issue(principal.getId().toString(), principal.getRole());
        AuthenticatedUser user = new AuthenticatedUser(principal.getId(), principal.getDisplayName(), principal.getRole());
        return new AuthResponse(issued.value(), "Bearer", issued.expiresInSeconds(), user);
    }
}
