package com.sitarabeads.backend.service;

import com.sitarabeads.backend.dto.PageResponse;
import com.sitarabeads.backend.dto.UserResponse;
import com.sitarabeads.backend.entity.User;
import com.sitarabeads.backend.exception.ResourceNotFoundException;
import com.sitarabeads.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public PageResponse<UserResponse> listUsers(int page, int size, String sortBy, String sortDir, String search) {
        String safeSortBy = switch (sortBy == null ? "id" : sortBy.toLowerCase()) {
            case "name" -> "name";
            case "email" -> "email";
            case "createdat", "created_at" -> "createdAt";
            case "updatedat", "updated_at" -> "updatedAt";
            default -> "id";
        };

        Sort.Direction direction = "desc".equalsIgnoreCase(sortDir) ? Sort.Direction.DESC : Sort.Direction.ASC;
        Pageable pageable = PageRequest.of(page, size, Sort.by(direction, safeSortBy));

        Page<User> userPage = userRepository.findAllWithSearch(
                (search == null || search.isBlank()) ? null : search.trim(),
                pageable
        );

        return PageResponse.from(userPage.map(UserResponse::from));
    }

    @Transactional(readOnly = true)
    public UserResponse getById(Integer id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
        return UserResponse.from(user);
    }
}
