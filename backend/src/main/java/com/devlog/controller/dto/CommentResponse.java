package com.devlog.controller.dto;

import com.devlog.domain.Comment;
import java.time.LocalDateTime;

public record CommentResponse(
        Long id,
        String content,
        AuthorSummary author,
        Long postId,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static CommentResponse from(Comment comment) {
        return new CommentResponse(
                comment.getId(),
                comment.getContent(),
                AuthorSummary.from(comment.getAuthor()),
                comment.getPost().getId(),
                comment.getCreatedAt(),
                comment.getUpdatedAt()
        );
    }
}
