package com.pulso.user.repository;

import com.pulso.user.entity.Role;
import com.pulso.user.entity.User;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByPhone(String phone);

    Optional<User> findByEmail(String email);

    boolean existsByPhone(String phone);

    boolean existsByEmail(String email);

    List<User> findByRoleOrderByNameAsc(Role role);

    long countByRole(Role role);

    List<User> findByRoleAndNameContainingIgnoreCaseOrderByNameAsc(
            Role role,
            String name);

    List<User> findByRoleAndEmailContainingIgnoreCaseOrderByNameAsc(
            Role role,
            String email);

    List<User> findByRoleAndPhoneContainingOrderByNameAsc(
            Role role,
            String phone);
}
