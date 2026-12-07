package com.webapp.bidtrax.auth;

import com.webapp.bidtrax.auth.dto.AuthResponse;
import com.webapp.bidtrax.auth.dto.LoginRequest;
import com.webapp.bidtrax.auth.dto.RegisterRequest;
import com.webapp.bidtrax.security.JwtService;
import com.webapp.bidtrax.security.UserPrincipal;
import com.webapp.bidtrax.user.User;
import com.webapp.bidtrax.user.UserRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;


    @Transactional
    public AuthResponse register(RegisterRequest registerRequest) {
        String normalizedEmail=registerRequest.email().trim().toLowerCase();
        if(userRepository.existsByEmail(normalizedEmail)) {
            throw new IllegalArgumentException("Email already in use");
        }

        User user=new User(normalizedEmail, registerRequest.displayName().trim(), passwordEncoder.encode(registerRequest.password()));

        User savedUser=userRepository.save(user);

        UserPrincipal principal=new UserPrincipal(savedUser);
        String token = jwtService.generateToken(principal);
        return AuthResponse.bearer(token, savedUser.getId(), savedUser.getEmail(),savedUser.getDisplayName());
    }

    @Transactional
    public AuthResponse login(LoginRequest loginRequest) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        loginRequest.email().trim().toLowerCase(),
                        loginRequest.password()
                )
        );
        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        User user= userRepository.findById(principal.getId()).orElseThrow(
                ()->new IllegalArgumentException("User not found")
        );
        String token=jwtService.generateToken(principal);
        return AuthResponse.bearer(token, user.getId(), user.getEmail(),user.getDisplayName());
    }
}
