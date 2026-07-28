package com.devlog.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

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
import java.lang.reflect.Field;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * CommentService 단위 테스트.
 *
 * 설계 메모
 * - 순수 단위 테스트(Mockito). Spring context 없이 빠르게 CRUD/쿼리 위임을 검증한다.
 * - update/delete 의 "소유자 아님" 케이스는 분기 자체가 목적이므로 {@code mock(Comment.class)} 를 사용해
 *   update/saveAndFlush/delete 가 호출되지 않았음을 검증한다.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("CommentService 단위 테스트")
class CommentServiceTest {

    @Mock
    private CommentRepository commentRepository;

    @Mock
    private PostRepository postRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private CommentService commentService;

    private static final Long AUTHOR_ID = 42L;
    private static final Long OTHER_USER_ID = 99L;
    private static final Long POST_ID = 7L;
    private static final Long COMMENT_ID = 3L;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    private User buildAuthor(Long id) {
        User user = User.create("author@devlog.com", "password1234", "author", passwordEncoder);
        setField(User.class, user, "id", id);
        return user;
    }

    private Post buildPost(Long id, User author) {
        Post post = Post.create("title", "content", author, Set.of());
        setField(Post.class, post, "id", id);
        return post;
    }

    private Comment buildPersistedComment(Long id, User author, Post post) {
        Comment comment = Comment.create("content", author, post);
        setField(Comment.class, comment, "id", id);
        return comment;
    }

    private static void setField(Class<?> clazz, Object target, String fieldName, Object value) {
        try {
            Field f = clazz.getDeclaredField(fieldName);
            f.setAccessible(true);
            f.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("failed to set field: " + fieldName, e);
        }
    }

    // =====================================================================
    // 1. create
    // =====================================================================

    @Nested
    @DisplayName("create")
    class Create {

        private AtomicReference<Comment> stubSaveAndFindDetail() {
            AtomicReference<Comment> savedRef = new AtomicReference<>();
            given(commentRepository.save(any(Comment.class))).willAnswer(inv -> {
                Comment c = inv.getArgument(0);
                setField(Comment.class, c, "id", COMMENT_ID);
                savedRef.set(c);
                return c;
            });
            given(commentRepository.findDetailById(COMMENT_ID))
                    .willAnswer(inv -> Optional.ofNullable(savedRef.get()));
            return savedRef;
        }

        @Test
        @DisplayName("정상 생성 — save 후 findDetailById 로 재조회해 author 가 로딩된 Comment 를 반환한다")
        void should_createAndSaveComment_when_requestIsValid() {
            // given
            User author = buildAuthor(AUTHOR_ID);
            Post post = buildPost(POST_ID, author);
            CommentCreateRequest req = new CommentCreateRequest("좋은 글이네요");

            given(postRepository.findById(POST_ID)).willReturn(Optional.of(post));
            given(userRepository.getReferenceById(AUTHOR_ID)).willReturn(author);
            stubSaveAndFindDetail();

            // when
            Comment result = commentService.create(POST_ID, AUTHOR_ID, req);

            // then
            assertThat(result).isNotNull();
            assertThat(result.getContent()).isEqualTo("좋은 글이네요");
            assertThat(result.getAuthor()).isSameAs(author);
            assertThat(result.getPost()).isSameAs(post);

            verify(postRepository).findById(POST_ID);
            verify(userRepository).getReferenceById(AUTHOR_ID);
            verify(commentRepository).findDetailById(COMMENT_ID);
        }

        @Test
        @DisplayName("Post 가 없으면 PostNotFoundException 을 던지고 save 는 호출되지 않는다")
        void should_throwPostNotFound_when_postDoesNotExist() {
            // given
            CommentCreateRequest req = new CommentCreateRequest("content");
            given(postRepository.findById(POST_ID)).willReturn(Optional.empty());

            // when / then
            assertThatThrownBy(() -> commentService.create(POST_ID, AUTHOR_ID, req))
                    .isInstanceOf(PostNotFoundException.class);

            verify(commentRepository, never()).save(any());
        }

        @Test
        @DisplayName("save 직후 findDetailById 가 비어 있으면 CommentNotFoundException 을 던진다")
        void should_throwCommentNotFound_when_commentDisappearsRightAfterSave() {
            // given
            User author = buildAuthor(AUTHOR_ID);
            Post post = buildPost(POST_ID, author);
            CommentCreateRequest req = new CommentCreateRequest("content");
            given(postRepository.findById(POST_ID)).willReturn(Optional.of(post));
            given(userRepository.getReferenceById(AUTHOR_ID)).willReturn(author);
            given(commentRepository.save(any(Comment.class))).willAnswer(inv -> {
                Comment c = inv.getArgument(0);
                setField(Comment.class, c, "id", COMMENT_ID);
                return c;
            });
            given(commentRepository.findDetailById(COMMENT_ID)).willReturn(Optional.empty());

            // when / then
            assertThatThrownBy(() -> commentService.create(POST_ID, AUTHOR_ID, req))
                    .isInstanceOf(CommentNotFoundException.class);
        }
    }

    // =====================================================================
    // 2. update
    // =====================================================================

    @Nested
    @DisplayName("update")
    class Update {

        @Test
        @DisplayName("정상 업데이트 — 작성자 본인이면 Comment.update 를 호출하고 saveAndFlush 한다")
        void should_updateAndSaveAndFlush_when_requesterIsAuthor() {
            // given
            User author = buildAuthor(AUTHOR_ID);
            Post post = buildPost(POST_ID, author);
            Comment comment = buildPersistedComment(COMMENT_ID, author, post);
            CommentUpdateRequest req = new CommentUpdateRequest("new content");

            given(commentRepository.findDetailById(COMMENT_ID)).willReturn(Optional.of(comment));
            given(commentRepository.saveAndFlush(comment)).willReturn(comment);

            // when
            Comment result = commentService.update(COMMENT_ID, AUTHOR_ID, req);

            // then
            assertThat(result).isSameAs(comment);
            assertThat(result.getContent()).isEqualTo("new content");

            verify(commentRepository).findDetailById(COMMENT_ID);
            verify(commentRepository).saveAndFlush(comment);
        }

        @Test
        @DisplayName("Comment 가 없으면 CommentNotFoundException 을 던지고 saveAndFlush 는 호출되지 않는다")
        void should_throwCommentNotFound_when_commentDoesNotExist() {
            // given
            CommentUpdateRequest req = new CommentUpdateRequest("content");
            given(commentRepository.findDetailById(COMMENT_ID)).willReturn(Optional.empty());

            // when / then
            assertThatThrownBy(() -> commentService.update(COMMENT_ID, AUTHOR_ID, req))
                    .isInstanceOf(CommentNotFoundException.class);

            verify(commentRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("작성자가 아니면 CommentAccessDeniedException 을 던지고 update/saveAndFlush 는 호출되지 않는다")
        void should_throwCommentAccessDenied_when_requesterIsNotAuthor() {
            // given
            Comment comment = mock(Comment.class);
            given(commentRepository.findDetailById(COMMENT_ID)).willReturn(Optional.of(comment));
            given(comment.isAuthoredBy(OTHER_USER_ID)).willReturn(false);

            CommentUpdateRequest req = new CommentUpdateRequest("content");

            // when / then
            assertThatThrownBy(() -> commentService.update(COMMENT_ID, OTHER_USER_ID, req))
                    .isInstanceOf(CommentAccessDeniedException.class);

            verify(comment, never()).update(any());
            verify(commentRepository, never()).saveAndFlush(any());
        }
    }

    // =====================================================================
    // 3. delete
    // =====================================================================

    @Nested
    @DisplayName("delete")
    class Delete {

        @Test
        @DisplayName("정상 삭제 — 작성자 본인이면 commentRepository.delete(comment) 를 호출한다")
        void should_deleteComment_when_requesterIsAuthor() {
            // given
            User author = buildAuthor(AUTHOR_ID);
            Post post = buildPost(POST_ID, author);
            Comment comment = buildPersistedComment(COMMENT_ID, author, post);
            given(commentRepository.findById(COMMENT_ID)).willReturn(Optional.of(comment));

            // when
            commentService.delete(COMMENT_ID, AUTHOR_ID);

            // then
            verify(commentRepository).delete(comment);
        }

        @Test
        @DisplayName("Comment 가 없으면 CommentNotFoundException 을 던지고 delete 는 호출되지 않는다")
        void should_throwCommentNotFound_when_commentDoesNotExist() {
            // given
            given(commentRepository.findById(COMMENT_ID)).willReturn(Optional.empty());

            // when / then
            assertThatThrownBy(() -> commentService.delete(COMMENT_ID, AUTHOR_ID))
                    .isInstanceOf(CommentNotFoundException.class);

            verify(commentRepository, never()).delete(any(Comment.class));
        }

        @Test
        @DisplayName("작성자가 아니면 CommentAccessDeniedException 을 던지고 delete 는 호출되지 않는다")
        void should_throwCommentAccessDenied_when_requesterIsNotAuthor() {
            // given
            Comment comment = mock(Comment.class);
            given(commentRepository.findById(COMMENT_ID)).willReturn(Optional.of(comment));
            given(comment.isAuthoredBy(OTHER_USER_ID)).willReturn(false);

            // when / then
            assertThatThrownBy(() -> commentService.delete(COMMENT_ID, OTHER_USER_ID))
                    .isInstanceOf(CommentAccessDeniedException.class);

            verify(commentRepository, never()).delete(any(Comment.class));
        }
    }

    // =====================================================================
    // 4. findByPost
    // =====================================================================

    @Nested
    @DisplayName("findByPost")
    class FindByPost {

        private final Pageable pageable = PageRequest.of(0, 20);

        @Test
        @DisplayName("Post 가 존재하면 commentRepository.findByPost_Id 결과를 그대로 반환한다")
        void should_delegateToRepository_when_postExists() {
            // given
            User author = buildAuthor(AUTHOR_ID);
            Post post = buildPost(POST_ID, author);
            Comment comment = buildPersistedComment(COMMENT_ID, author, post);
            Page<Comment> page = new PageImpl<>(java.util.List.of(comment), pageable, 1);
            given(postRepository.existsById(POST_ID)).willReturn(true);
            given(commentRepository.findByPost_Id(POST_ID, pageable)).willReturn(page);

            // when
            Page<Comment> result = commentService.findByPost(POST_ID, pageable);

            // then
            assertThat(result).isSameAs(page);
            verify(commentRepository).findByPost_Id(eq(POST_ID), eq(pageable));
        }

        @Test
        @DisplayName("Post 가 없으면 PostNotFoundException 을 던지고 findByPost_Id 는 호출되지 않는다")
        void should_throwPostNotFound_when_postDoesNotExist() {
            // given
            given(postRepository.existsById(POST_ID)).willReturn(false);

            // when / then
            assertThatThrownBy(() -> commentService.findByPost(POST_ID, pageable))
                    .isInstanceOf(PostNotFoundException.class);

            verify(commentRepository, never()).findByPost_Id(anyLong(), any());
        }
    }
}
