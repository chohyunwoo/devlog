package com.devlog.controller;

import com.devlog.controller.dto.CommentCreateRequest;
import com.devlog.controller.dto.CommentResponse;
import com.devlog.controller.dto.CommentUpdateRequest;
import com.devlog.controller.dto.PageResponse;
import com.devlog.domain.Comment;
import com.devlog.security.AuthenticatedUser;
import com.devlog.service.CommentService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CommentController {

    private final CommentService commentService;

    public CommentController(CommentService commentService) {
        this.commentService = commentService;
    }

    @PostMapping("/api/posts/{postId}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public CommentResponse create(
            @PathVariable Long postId,
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody CommentCreateRequest request
    ) {
        Comment comment = commentService.create(postId, principal.userId(), request);
        return CommentResponse.from(comment);
    }

    @GetMapping("/api/posts/{postId}/comments")
    public PageResponse<CommentResponse> list(
            @PathVariable Long postId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.ASC)
            Pageable pageable
    ) {
        Page<Comment> page = commentService.findByPost(postId, pageable);
        return PageResponse.from(page.map(CommentResponse::from));
    }

    @PutMapping("/api/comments/{commentId}")
    public CommentResponse update(
            @PathVariable Long commentId,
            @AuthenticationPrincipal AuthenticatedUser principal,
            @Valid @RequestBody CommentUpdateRequest request
    ) {
        Comment comment = commentService.update(commentId, principal.userId(), request);
        return CommentResponse.from(comment);
    }

    @DeleteMapping("/api/comments/{commentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @PathVariable Long commentId,
            @AuthenticationPrincipal AuthenticatedUser principal
    ) {
        commentService.delete(commentId, principal.userId());
    }
}
