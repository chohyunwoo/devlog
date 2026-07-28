package com.devlog.common.exception;

public class CommentAccessDeniedException extends RuntimeException {

    public CommentAccessDeniedException() {
        super("Not the comment author");
    }
}
