package com.parcelpath.user.repository;

import com.parcelpath.user.entity.User;
import com.parcelpath.user.entity.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByUniversityId(String universityId);

    boolean existsByUniversityId(String universityId);

    boolean existsByEmail(String email);

    Optional<User> findFirstByRole(Role role);
}
