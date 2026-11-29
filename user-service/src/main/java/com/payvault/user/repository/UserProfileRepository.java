package com.payvault.user.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.payvault.user.entity.UserProfile;

public interface UserProfileRepository extends JpaRepository<UserProfile, Long> {

    Optional<UserProfile> findByEmailIgnoreCase(String email);
}
