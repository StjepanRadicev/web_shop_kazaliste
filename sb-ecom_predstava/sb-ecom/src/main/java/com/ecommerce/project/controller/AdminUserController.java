package com.ecommerce.project.controller;

import com.ecommerce.project.model.AppRole;
import com.ecommerce.project.payload.AdminUserDTO;
import com.ecommerce.project.payload.UpdateUserBlockedRequest;
import com.ecommerce.project.payload.UpdateUserRoleRequest;
import com.ecommerce.project.service.AdminUserService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;

@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
public class AdminUserController {

    private final AdminUserService adminUserService;


    @GetMapping
    public ResponseEntity<Page<AdminUserDTO>> getAllUsers(

            @RequestParam(defaultValue = "0")
            int pageNumber,

            @RequestParam(defaultValue = "10")
            int pageSize,

            @RequestParam(defaultValue = "")
            String search,

            @RequestParam(required = false)
            Boolean blocked,

            @RequestParam(required = false)
            Boolean emailVerified,

            @RequestParam(required = false)
            AppRole role
    ) {

        Pageable pageable = PageRequest.of(
                pageNumber,
                pageSize,
                Sort.by("userId").descending()
        );

        Page<AdminUserDTO> users = adminUserService.getAllUsers(
                search,
                blocked,
                emailVerified,
                role,
                pageable
        );

        return ResponseEntity.ok(users);
    }
    

    @PatchMapping("/{userId}/role")
    public ResponseEntity<Void> updateUserRole(
            @PathVariable Long userId,
            @Valid @RequestBody UpdateUserRoleRequest request,
            Authentication authentication
    ) {

        adminUserService.updateUserRole(
                userId,
                request.getRole(),
                authentication.getName()
        );

        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{userId}")
    public ResponseEntity<Void> deleteUser(
            @PathVariable Long userId,
            Authentication authentication
    ) {

        adminUserService.deleteUser(
                userId,
                authentication.getName()
        );

        return ResponseEntity.noContent().build();
    }


    @PatchMapping("/{userId}/blocked")
    public ResponseEntity<Void> updateUserBlockedStatus(
            @PathVariable Long userId,
            @Valid @RequestBody UpdateUserBlockedRequest request,
            Authentication authentication
    ) {

        adminUserService.updateUserBlockedStatus(
                userId,
                request.getBlocked(),
                authentication.getName()
        );

        return ResponseEntity.noContent().build();
    }
}