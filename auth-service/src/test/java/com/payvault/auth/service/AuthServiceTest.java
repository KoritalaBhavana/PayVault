package com.payvault.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.Map;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import feign.FeignException;
import feign.Request;
import feign.Response;
import com.payvault.auth.client.UserServiceClient;
import com.payvault.auth.dto.SignupRequest;
import com.payvault.auth.dto.UserProfileProvisionRequest;
import com.payvault.auth.entity.User;
import com.payvault.auth.exception.UserServiceUnavailableException;
import com.payvault.auth.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private JwtService jwtService;

    @Mock
    private UserServiceClient userServiceClient;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(
                userRepository, jwtService, userServiceClient, "test-token");
    }

    @Test
    void signupStoresBcryptPasswordAndProvisionsMatchingUserId() {
        when(userRepository.findByEmailIgnoreCase("person@example.test"))
                .thenReturn(Optional.empty());
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            ReflectionTestUtils.setField(user, "id", 127L);
            return user;
        });

        assertThat(authService.signup(signupRequest())).isEqualTo("User registered successfully");

        org.mockito.ArgumentCaptor<User> userCaptor =
                org.mockito.ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(userCaptor.capture());
        assertThat(userCaptor.getValue().getPassword())
                .isNotEqualTo("StrongPassword123!")
                .startsWith("$2");

        verify(userServiceClient).provisionProfile(
                new UserProfileProvisionRequest(
                        127L, "Person Name", "person@example.test", "+15551234567"),
                "test-token");
    }

    @Test
    void signupRejectsDuplicateEmailWithoutCreatingProfile() {
        when(userRepository.findByEmailIgnoreCase("person@example.test"))
                .thenReturn(Optional.of(new User()));

        assertThat(authService.signup(signupRequest()))
                .isEqualTo("Email already registered");

        verify(userRepository, never()).saveAndFlush(any(User.class));
        verify(userServiceClient, never()).provisionProfile(any(), any());
    }

    @Test
    void signupFailsWhenUserServiceIsNotConfigured() {
        authService = new AuthService(userRepository, jwtService, userServiceClient, "");
        when(userRepository.findByEmailIgnoreCase("person@example.test"))
                .thenReturn(Optional.empty());
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            ReflectionTestUtils.setField(user, "id", 128L);
            return user;
        });

        assertThatThrownBy(() -> authService.signup(signupRequest()))
                .isInstanceOf(UserServiceUnavailableException.class);
        verify(userServiceClient, never()).provisionProfile(
                any(UserProfileProvisionRequest.class), eq(""));
    }

    @Test
    void signupRollsBackWhenUserServiceRejectsProvisioning() {
        when(userRepository.findByEmailIgnoreCase("person@example.test"))
                .thenReturn(Optional.empty());
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            ReflectionTestUtils.setField(user, "id", 129L);
            return user;
        });

        Request request = Request.create(
                Request.HttpMethod.POST,
                "http://user-service/api/users/internal",
                Map.of(),
                null,
                StandardCharsets.UTF_8);
        FeignException failure = FeignException.errorStatus(
                "UserServiceClient#provisionProfile",
                Response.builder().status(503).request(request).build());
        doThrow(failure).when(userServiceClient).provisionProfile(
                any(UserProfileProvisionRequest.class), eq("test-token"));

        assertThatThrownBy(() -> authService.signup(signupRequest()))
                .isInstanceOf(UserServiceUnavailableException.class)
                .hasCause(failure);
        verify(userServiceClient).provisionProfile(
                any(UserProfileProvisionRequest.class), eq("test-token"));
    }

    private SignupRequest signupRequest() {
        SignupRequest request = new SignupRequest();
        request.setFullName(" Person Name ");
        request.setEmail(" PERSON@example.test ");
        request.setPassword("StrongPassword123!");
        request.setPhoneNumber("+15551234567");
        return request;
    }
}
