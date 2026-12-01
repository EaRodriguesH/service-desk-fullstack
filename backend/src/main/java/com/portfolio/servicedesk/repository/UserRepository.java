package com.portfolio.servicedesk.repository;

import com.portfolio.servicedesk.domain.Role;
import com.portfolio.servicedesk.domain.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<UserEntity, UUID> {
    Optional<UserEntity> findByEmailIgnoreCase(String email);
    List<UserEntity> findByRoleInOrderByFullNameAsc(List<Role> roles);
}
