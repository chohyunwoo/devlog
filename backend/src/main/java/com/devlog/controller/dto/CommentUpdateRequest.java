package com.devlog.controller.dto;

import com.devlog.domain.Comment;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CommentUpdateRequest(
        @NotBlank
        @Size(max = Comment.MAX_CONTENT_LENGTH)
        String content
) {
}
