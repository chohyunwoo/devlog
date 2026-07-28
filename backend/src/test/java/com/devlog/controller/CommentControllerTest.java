package com.devlog.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.devlog.common.exception.CommentAccessDeniedException;
import com.devlog.common.exception.CommentNotFoundException;
import com.devlog.common.exception.GlobalExceptionHandler;
import com.devlog.common.exception.PostNotFoundException;
import com.devlog.controller.dto.CommentCreateRequest;
import com.devlog.controller.dto.CommentUpdateRequest;
import com.devlog.domain.Comment;
import com.devlog.domain.Post;
import com.devlog.domain.User;
import com.devlog.security.AuthenticatedUser;
import com.devlog.security.JwtAuthenticationFilter;
import com.devlog.security.SecurityConfig;
import com.devlog.service.CommentService;
import java.lang.reflect.Field;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

/**
 * CommentController 슬라이스 테스트.
 *
 * 설계 메모 — {@code PostControllerTest} 와 동일한 접근을 따른다.
 * - SecurityConfig / JwtAuthenticationFilter 는 excludeFilters 로 스캔에서 제외하고,
 *   @AutoConfigureMockMvc(addFilters = false) 로 Spring Security 필터 체인을 우회한다.
 * - @AuthenticationPrincipal AuthenticatedUser 주입은 SecurityContextHolder 를 직접 세팅해 해결한다.
 * - GlobalExceptionHandler 는 @Import 로 명시적으로 로드한다.
 * - CommentService 는 @MockitoBean 으로 스텁한다.
 */
@WebMvcTest(
        controllers = CommentController.class,
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = {SecurityConfig.class, JwtAuthenticationFilter.class}
        )
)
@Import(GlobalExceptionHandler.class)
@AutoConfigureMockMvc(addFilters = false)
@DisplayName("CommentController 슬라이스 테스트")
class CommentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private CommentService commentService;

    private static final Long AUTHOR_ID = 42L;
    private static final String AUTHOR_EMAIL = "author@devlog.com";
    private static final String AUTHOR_NICKNAME = "author";
    private static final Long POST_ID = 7L;
    private static final Long COMMENT_ID = 3L;
    private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 4, 13, 10, 0, 0);

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    private AuthenticatedUser principal() {
        return new AuthenticatedUser(AUTHOR_ID, AUTHOR_EMAIL);
    }

    @BeforeEach
    void setUpSecurityContext() {
        UsernamePasswordAuthenticationToken token =
                new UsernamePasswordAuthenticationToken(principal(), null, List.of());
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(token);
        SecurityContextHolder.setContext(context);
    }

    @AfterEach
    void clearAuth() {
        SecurityContextHolder.clearContext();
    }

    private User buildAuthor(Long id) {
        User user = User.create(AUTHOR_EMAIL, "password1234", AUTHOR_NICKNAME, passwordEncoder);
        setField(User.class, user, "id", id);
        return user;
    }

    private Post buildPost(Long id, User author) {
        Post post = Post.create("title", "content", author, Set.of());
        setField(Post.class, post, "id", id);
        return post;
    }

    private Comment buildPersistedComment(Long id, User author, Post post, String content) {
        Comment comment = Comment.create(content, author, post);
        setField(Comment.class, comment, "id", id);
        setField(Comment.class, comment, "createdAt", FIXED_TIME);
        setField(Comment.class, comment, "updatedAt", FIXED_TIME);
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
    // POST /api/posts/{postId}/comments — 생성
    // =====================================================================

    @Nested
    @DisplayName("POST /api/posts/{postId}/comments")
    class CreateComment {

        @Test
        @DisplayName("인증 + 유효 요청이면 201 Created 와 CommentResponse 를 반환한다")
        void should_return201WithCommentResponse_when_requestIsValid() throws Exception {
            // given
            User author = buildAuthor(AUTHOR_ID);
            Post post = buildPost(POST_ID, author);
            Comment created = buildPersistedComment(COMMENT_ID, author, post, "좋은 글이네요");
            given(commentService.create(eq(POST_ID), eq(AUTHOR_ID), any(CommentCreateRequest.class)))
                    .willReturn(created);

            CommentCreateRequest req = new CommentCreateRequest("좋은 글이네요");
            String body = objectMapper.writeValueAsString(req);

            // when / then
            mockMvc.perform(post("/api/posts/" + POST_ID + "/comments")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isCreated())
                    .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$.id").value(COMMENT_ID))
                    .andExpect(jsonPath("$.content").value("좋은 글이네요"))
                    .andExpect(jsonPath("$.author.id").value(AUTHOR_ID))
                    .andExpect(jsonPath("$.author.nickname").value(AUTHOR_NICKNAME))
                    .andExpect(jsonPath("$.postId").value(POST_ID))
                    .andExpect(jsonPath("$.createdAt").exists())
                    .andExpect(jsonPath("$.updatedAt").exists());

            verify(commentService).create(eq(POST_ID), eq(AUTHOR_ID), any(CommentCreateRequest.class));
        }

        @Test
        @DisplayName("content 가 빈 문자열이면 400 INVALID_REQUEST 를 반환한다")
        void should_return400_when_contentIsBlank() throws Exception {
            // given
            CommentCreateRequest req = new CommentCreateRequest("");
            String body = objectMapper.writeValueAsString(req);

            // when / then
            mockMvc.perform(post("/api/posts/" + POST_ID + "/comments")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                    .andExpect(jsonPath("$.fieldErrors[?(@.field == 'content')]").exists());
        }

        @Test
        @DisplayName("content 가 1001자(상한 초과)면 400 INVALID_REQUEST 를 반환한다")
        void should_return400_when_contentExceedsMaxLength() throws Exception {
            // given: Comment.MAX_CONTENT_LENGTH == 1000, 따라서 1001자는 @Size 위반
            String tooLong = "a".repeat(1001);
            CommentCreateRequest req = new CommentCreateRequest(tooLong);
            String body = objectMapper.writeValueAsString(req);

            // when / then
            mockMvc.perform(post("/api/posts/" + POST_ID + "/comments")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                    .andExpect(jsonPath("$.fieldErrors[?(@.field == 'content')]").exists());
        }

        @Test
        @DisplayName("서비스가 PostNotFoundException 을 던지면 404 POST_NOT_FOUND 를 반환한다")
        void should_return404_when_postDoesNotExist() throws Exception {
            // given
            given(commentService.create(eq(POST_ID), eq(AUTHOR_ID), any(CommentCreateRequest.class)))
                    .willThrow(new PostNotFoundException());

            CommentCreateRequest req = new CommentCreateRequest("content");
            String body = objectMapper.writeValueAsString(req);

            // when / then
            mockMvc.perform(post("/api/posts/" + POST_ID + "/comments")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("POST_NOT_FOUND"));
        }
    }

    // =====================================================================
    // GET /api/posts/{postId}/comments — 목록
    // =====================================================================

    @Nested
    @DisplayName("GET /api/posts/{postId}/comments")
    class ListComments {

        @Test
        @DisplayName("기본 목록 조회 — 200 OK 와 PageResponse 스키마를 반환한다")
        void should_return200WithPageResponse_when_postExists() throws Exception {
            // given
            User author = buildAuthor(AUTHOR_ID);
            Post post = buildPost(POST_ID, author);
            Comment comment = buildPersistedComment(COMMENT_ID, author, post, "c1");
            Pageable pageable = PageRequest.of(0, 20);
            Page<Comment> page = new PageImpl<>(List.of(comment), pageable, 1);
            given(commentService.findByPost(eq(POST_ID), any(Pageable.class))).willReturn(page);

            // when / then
            mockMvc.perform(get("/api/posts/" + POST_ID + "/comments"))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                    .andExpect(jsonPath("$.content").isArray())
                    .andExpect(jsonPath("$.content[0].id").value(COMMENT_ID))
                    .andExpect(jsonPath("$.content[0].content").value("c1"))
                    .andExpect(jsonPath("$.content[0].author.id").value(AUTHOR_ID))
                    .andExpect(jsonPath("$.page").value(0))
                    .andExpect(jsonPath("$.size").value(20))
                    .andExpect(jsonPath("$.totalElements").value(1));

            verify(commentService).findByPost(eq(POST_ID), any(Pageable.class));
        }

        @Test
        @DisplayName("존재하지 않는 postId 면 404 POST_NOT_FOUND 를 반환한다")
        void should_return404_when_postDoesNotExist() throws Exception {
            // given
            given(commentService.findByPost(eq(POST_ID), any(Pageable.class)))
                    .willThrow(new PostNotFoundException());

            // when / then
            mockMvc.perform(get("/api/posts/" + POST_ID + "/comments"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("POST_NOT_FOUND"));
        }
    }

    // =====================================================================
    // PUT /api/comments/{commentId} — 수정
    // =====================================================================

    @Nested
    @DisplayName("PUT /api/comments/{commentId}")
    class UpdateComment {

        @Test
        @DisplayName("인증 + 유효 요청 + 본인 댓글이면 200 OK 와 CommentResponse 를 반환한다")
        void should_return200_when_updateSucceeds() throws Exception {
            // given
            User author = buildAuthor(AUTHOR_ID);
            Post post = buildPost(POST_ID, author);
            Comment updated = buildPersistedComment(COMMENT_ID, author, post, "new content");
            given(commentService.update(eq(COMMENT_ID), eq(AUTHOR_ID), any(CommentUpdateRequest.class)))
                    .willReturn(updated);

            CommentUpdateRequest req = new CommentUpdateRequest("new content");
            String body = objectMapper.writeValueAsString(req);

            // when / then
            mockMvc.perform(put("/api/comments/" + COMMENT_ID)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(COMMENT_ID))
                    .andExpect(jsonPath("$.content").value("new content"));

            verify(commentService).update(eq(COMMENT_ID), eq(AUTHOR_ID), any(CommentUpdateRequest.class));
        }

        @Test
        @DisplayName("본문 검증 실패(content 빈 문자열)면 400 INVALID_REQUEST 를 반환한다")
        void should_return400_when_updateBodyIsInvalid() throws Exception {
            // given
            CommentUpdateRequest req = new CommentUpdateRequest("");
            String body = objectMapper.writeValueAsString(req);

            // when / then
            mockMvc.perform(put("/api/comments/" + COMMENT_ID)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                    .andExpect(jsonPath("$.fieldErrors[?(@.field == 'content')]").exists());
        }

        @Test
        @DisplayName("다른 사용자가 수정을 시도하면 (CommentAccessDeniedException) 403 FORBIDDEN 을 반환한다")
        void should_return403_when_requesterIsNotAuthor() throws Exception {
            // given
            given(commentService.update(anyLong(), anyLong(), any(CommentUpdateRequest.class)))
                    .willThrow(new CommentAccessDeniedException());

            CommentUpdateRequest req = new CommentUpdateRequest("c");
            String body = objectMapper.writeValueAsString(req);

            // when / then
            mockMvc.perform(put("/api/comments/" + COMMENT_ID)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }

        @Test
        @DisplayName("없는 Comment 를 수정 시도하면 (CommentNotFoundException) 404 COMMENT_NOT_FOUND 를 반환한다")
        void should_return404_when_commentDoesNotExist() throws Exception {
            // given
            given(commentService.update(anyLong(), anyLong(), any(CommentUpdateRequest.class)))
                    .willThrow(new CommentNotFoundException());

            CommentUpdateRequest req = new CommentUpdateRequest("c");
            String body = objectMapper.writeValueAsString(req);

            // when / then
            mockMvc.perform(put("/api/comments/" + COMMENT_ID)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("COMMENT_NOT_FOUND"));
        }
    }

    // =====================================================================
    // DELETE /api/comments/{commentId}
    // =====================================================================

    @Nested
    @DisplayName("DELETE /api/comments/{commentId}")
    class DeleteComment {

        @Test
        @DisplayName("본인 댓글 삭제 시 204 No Content 와 빈 본문을 반환한다")
        void should_return204_when_deleteSucceeds() throws Exception {
            // when / then
            mockMvc.perform(delete("/api/comments/" + COMMENT_ID))
                    .andExpect(status().isNoContent())
                    .andExpect(content().string(""));

            verify(commentService).delete(COMMENT_ID, AUTHOR_ID);
        }

        @Test
        @DisplayName("다른 사용자가 삭제를 시도하면 403 FORBIDDEN 을 반환한다")
        void should_return403_when_requesterIsNotAuthor() throws Exception {
            // given
            org.mockito.BDDMockito.willThrow(new CommentAccessDeniedException())
                    .given(commentService).delete(anyLong(), anyLong());

            // when / then
            mockMvc.perform(delete("/api/comments/" + COMMENT_ID))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }

        @Test
        @DisplayName("없는 Comment 삭제 시도 시 404 COMMENT_NOT_FOUND 를 반환한다")
        void should_return404_when_commentDoesNotExist() throws Exception {
            // given
            org.mockito.BDDMockito.willThrow(new CommentNotFoundException())
                    .given(commentService).delete(anyLong(), anyLong());

            // when / then
            mockMvc.perform(delete("/api/comments/" + COMMENT_ID))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("COMMENT_NOT_FOUND"));
        }
    }

    // =====================================================================
    // 응답 스키마 락 (키 집합 고정 — PII/over-posting 회귀 방어)
    // =====================================================================

    @Nested
    @DisplayName("응답 스키마 락")
    class ResponseSchemaLock {

        @Test
        @DisplayName("CommentResponse 는 정확히 id/content/author/postId/createdAt/updatedAt 6개 키만 존재한다")
        void should_exposeExactlySixFields_inCommentResponseBody() throws Exception {
            // given
            User author = buildAuthor(AUTHOR_ID);
            Post post = buildPost(POST_ID, author);
            Comment comment = buildPersistedComment(COMMENT_ID, author, post, "content");
            given(commentService.update(eq(COMMENT_ID), eq(AUTHOR_ID), any(CommentUpdateRequest.class)))
                    .willReturn(comment);

            CommentUpdateRequest req = new CommentUpdateRequest("content");
            String body = objectMapper.writeValueAsString(req);

            // when
            String responseBody = mockMvc.perform(put("/api/comments/" + COMMENT_ID)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();

            // then
            @SuppressWarnings("unchecked")
            Map<String, Object> parsed = objectMapper.readValue(responseBody, LinkedHashMap.class);
            org.assertj.core.api.Assertions.assertThat(parsed.keySet())
                    .containsExactlyInAnyOrder(
                            "id", "content", "author", "postId", "createdAt", "updatedAt");
        }
    }
}
