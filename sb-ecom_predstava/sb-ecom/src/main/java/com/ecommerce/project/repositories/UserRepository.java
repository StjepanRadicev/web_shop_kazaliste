package com.ecommerce.project.repositories;

import com.ecommerce.project.model.AppRole;
import com.ecommerce.project.model.User;
import jakarta.persistence.LockModeType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    Optional<User> findByUserName(String username);

    boolean existsByUserName(@NotBlank @Size(min = 3, max = 20) String username);

    boolean existsByEmail(@NotBlank @Size(max = 50) @Email String email);

    Page<User> findByUserNameContainingIgnoreCaseOrEmailContainingIgnoreCase( String userName, String email, Pageable pageable  );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.userId = :userId")
    Optional<User> findByIdForUpdate(
            @Param("userId") Long userId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.email = :email")
    Optional<User> findByEmailForUpdate(
            @Param("email") String email
    );


    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.userName = :username")
    Optional<User> findByUserNameForUpdate(
            @Param("username") String username
    );



    @Query("""
    SELECT u
    FROM User u
    WHERE (
        :search = ''
        OR LOWER(u.userName) LIKE LOWER(CONCAT('%', :search, '%'))
        OR LOWER(u.email) LIKE LOWER(CONCAT('%', :search, '%'))
    )

    AND (
        :blocked IS NULL
        OR u.blocked = :blocked
    )

    AND (
        :emailVerified IS NULL
        OR u.emailVerified = :emailVerified
    )

    AND (
        :role IS NULL
        OR EXISTS (
            SELECT r.roleId
            FROM User usr
            JOIN usr.roles r
            WHERE usr.userId = u.userId
            AND r.roleName = :role
        )
    )
    """)
    Page<User> findAdminUsers(
            @Param("search") String search,
            @Param("blocked") Boolean blocked,
            @Param("emailVerified") Boolean emailVerified,
            @Param("role") AppRole role,
            Pageable pageable
    );
}
