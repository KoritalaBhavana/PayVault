package com.payvault.user.service;

import java.util.List;
import java.util.Locale;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.payvault.user.dto.UserProfileRequest;
import com.payvault.user.dto.UserProfileUpdateRequest;
import com.payvault.user.entity.UserProfile;
import com.payvault.user.exception.ConflictException;
import com.payvault.user.exception.UserProfileNotFoundException;
import com.payvault.user.repository.UserProfileRepository;

@Service
public class UserProfileService {

    private final UserProfileRepository repository;

    public UserProfileService(UserProfileRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public UserProfile provision(UserProfileRequest request) {
        String email = normalizeEmail(request.email());
        UserProfile existingById = repository.findById(request.userId()).orElse(null);
        if (existingById != null) {
            if (!existingById.getEmail().equals(email)) {
                throw new ConflictException("The user ID is already linked to another email");
            }
            return existingById;
        }

        if (repository.findByEmailIgnoreCase(email).isPresent()) {
            throw new ConflictException("Email is already linked to another user");
        }

        return repository.save(new UserProfile(
                request.userId(),
                request.fullName().trim(),
                email,
                request.phoneNumber()
        ));
    }

    @Transactional(readOnly = true)
    public List<UserProfile> findAll() {
        return repository.findAll(Sort.by(Sort.Direction.ASC, "userId"));
    }

    @Transactional(readOnly = true)
    public UserProfile findById(Long userId) {
        return repository.findById(userId)
                .orElseThrow(() -> new UserProfileNotFoundException(userId));
    }

    @Transactional
    public UserProfile update(Long userId, UserProfileUpdateRequest request) {
        UserProfile profile = findById(userId);
        if (!profile.isActive()) {
            throw new ConflictException("A deactivated profile cannot be updated");
        }
        profile.setFullName(request.fullName().trim());
        profile.setPhoneNumber(request.phoneNumber());
        return repository.save(profile);
    }

    @Transactional
    public void deactivate(Long userId) {
        UserProfile profile = findById(userId);
        profile.deactivate();
        repository.save(profile);
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
