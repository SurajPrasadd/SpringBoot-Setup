package com.sitarabeads.backend.client.dto;

public record TodoDto(Long userId, Long id, String title, boolean completed) {
}