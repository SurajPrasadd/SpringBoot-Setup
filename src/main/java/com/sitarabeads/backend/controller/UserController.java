package com.sitarabeads.backend.controller;

import com.sitarabeads.backend.dto.ApiResponse;
import com.sitarabeads.backend.dto.PageResponse;
import com.sitarabeads.backend.dto.UserResponse;
import com.sitarabeads.backend.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    /**
     * GET /api/v1/users
     * Query params: page, size, sortBy (id|name|email|createdAt|updatedAt), sortDir (asc|desc), search
     */
    @GetMapping
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public ResponseEntity<ApiResponse<PageResponse<UserResponse>>> listUsers(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir,
            @RequestParam(required = false) String search
    ) {
        size = Math.min(Math.max(size, 1), 100);
        page = Math.max(page, 0);

        PageResponse<UserResponse> result = userService.listUsers(page, size, sortBy, sortDir, search);
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    public ResponseEntity<ApiResponse<UserResponse>> getUser(@PathVariable Integer id) {
        return ResponseEntity.ok(ApiResponse.success(userService.getById(id)));
    }
}
