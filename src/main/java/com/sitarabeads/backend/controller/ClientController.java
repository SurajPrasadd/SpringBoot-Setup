package com.sitarabeads.backend.controller;

import com.sitarabeads.backend.client.dto.PostDto;
import com.sitarabeads.backend.client.dto.TodoDto;
import com.sitarabeads.backend.client.service.PostService;
import com.sitarabeads.backend.client.service.TodoService;
import com.sitarabeads.backend.dto.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/client")
@RequiredArgsConstructor
public class ClientController {

    private final TodoService todoService;
    private final PostService postService;

    // ========== TODO endpoints ==========

    @GetMapping("/todos")
    public ResponseEntity<ApiResponse<List<TodoDto>>> getAllTodos() {
        List<TodoDto> todos = todoService.findAll();
        return ResponseEntity.ok(ApiResponse.success(todos));
    }

    @GetMapping("/todos/{id}")
    public ResponseEntity<ApiResponse<TodoDto>> getTodoById(@PathVariable Long id) {
        TodoDto todo = todoService.findById(id);
        return ResponseEntity.ok(ApiResponse.success(todo));
    }

    @PostMapping("/todos")
    public ResponseEntity<ApiResponse<TodoDto>> createTodo(@RequestBody TodoDto todo) {
        TodoDto created = todoService.create(todo);
        return ResponseEntity.ok(ApiResponse.success("Todo created successfully", created));
    }

    @PutMapping("/todos/{id}")
    public ResponseEntity<ApiResponse<TodoDto>> updateTodo(@PathVariable Long id, @RequestBody TodoDto todo) {
        TodoDto updated = todoService.update(id, todo);
        return ResponseEntity.ok(ApiResponse.success("Todo updated successfully", updated));
    }

    @DeleteMapping("/todos/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteTodo(@PathVariable Long id) {
        todoService.delete(id);
        return ResponseEntity.ok(ApiResponse.success("Todo deleted successfully", null));
    }

    // ========== POST endpoints ==========

    @GetMapping("/posts")
    public ResponseEntity<ApiResponse<List<PostDto>>> getAllPosts() {
        List<PostDto> posts = postService.findAll();
        return ResponseEntity.ok(ApiResponse.success(posts));
    }

    @GetMapping("/posts/{id}")
    public ResponseEntity<ApiResponse<PostDto>> getPostById(@PathVariable Long id) {
        PostDto post = postService.findById(id);
        return ResponseEntity.ok(ApiResponse.success(post));
    }

    @PostMapping("/posts")
    public ResponseEntity<ApiResponse<PostDto>> createPost(@RequestBody PostDto post) {
        PostDto created = postService.create(post);
        return ResponseEntity.ok(ApiResponse.success("Post created successfully", created));
    }

    @PutMapping("/posts/{id}")
    public ResponseEntity<ApiResponse<PostDto>> updatePost(@PathVariable Long id, @RequestBody PostDto post) {
        PostDto updated = postService.update(id, post);
        return ResponseEntity.ok(ApiResponse.success("Post updated successfully", updated));
    }

    @DeleteMapping("/posts/{id}")
    public ResponseEntity<ApiResponse<Void>> deletePost(@PathVariable Long id) {
        postService.delete(id);
        return ResponseEntity.ok(ApiResponse.success("Post deleted successfully", null));
    }
}