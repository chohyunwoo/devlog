package com.devlog.service;

import com.devlog.common.exception.CommentAccessDeniedException;
import com.devlog.common.exception.CommentNotFoundException;
import com.devlog.common.exception.PostNotFoundException;
import com.devlog.controller.dto.CommentCreateRequest;
import com.devlog.controller.dto.CommentUpdateRequest;
import com.devlog.domain.Comment;
import com.devlog.domain.Post;
import com.devlog.domain.User;
import com.devlog.repository.CommentRepository;
import com.devlog.repository.PostRepository;
import com.devlog.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class CommentService {

    private final CommentRepository commentRepository;
    private final PostRepository postRepository;
    private final UserRepository userRepository;

    public CommentService(
            CommentRepository commentRepository,
            PostRepository postRepository,
            UserRepository userRepository
    ) {
        this.commentRepository = commentRepository;
        this.postRepository = postRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public Comment create(Long postId, Long authorId, CommentCreateRequest request) {
        Post post = postRepository.findById(postId).orElseThrow(PostNotFoundException::new);
        User author = userRepository.getReferenceById(authorId);
        Comment comment = Comment.create(request.content(), author, post);
        Comment saved = commentRepository.save(comment);
        // open-in-view=false 환경에서 컨트롤러가 comment.getAuthor() 를 접근할 때
        // LazyInitializationException 이 나지 않도록 JOIN FETCH 가 붙은
        // findDetailById 경로로 재조회해 author 를 즉시 로딩한 상태로 반환한다.
        return commentRepository.findDetailById(saved.getId())
                .orElseThrow(CommentNotFoundException::new);
    }

    @Transactional
    public Comment update(Long commentId, Long authorId, CommentUpdateRequest request) {
        Comment comment = commentRepository.findDetailById(commentId)
                .orElseThrow(CommentNotFoundException::new);
        if (!comment.isAuthoredBy(authorId)) {
            throw new CommentAccessDeniedException();
        }
        comment.update(request.content());
        return commentRepository.saveAndFlush(comment);
    }

    @Transactional
    public void delete(Long commentId, Long authorId) {
        Comment comment = commentRepository.findById(commentId)
                .orElseThrow(CommentNotFoundException::new);
        if (!comment.isAuthoredBy(authorId)) {
            throw new CommentAccessDeniedException();
        }
        commentRepository.delete(comment);
    }

    public Page<Comment> findByPost(Long postId, Pageable pageable) {
        if (!postRepository.existsById(postId)) {
            throw new PostNotFoundException();
        }
        return commentRepository.findByPost_Id(postId, pageable);
    }
}
