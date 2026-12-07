package hu.unideb.inf.backend.repository;

import hu.unideb.inf.backend.model.entity.UserEntity;
import hu.unideb.inf.core.enums.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<UserEntity, Long> {

    Optional<UserEntity> findByUsername(String username);

    boolean existsByUsername(String username);

    List<UserEntity> findAllByActiveTrue();

    List<UserEntity> findByRole(Role role);

    long countByRoleAndActiveTrue(Role role);
}
