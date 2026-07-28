package com.devlog.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Comment 엔티티의 순수 도메인 로직에 대한 단위 테스트.
 * Spring context 없이 실제 BCryptPasswordEncoder로 준비한 User를 author로 사용한다.
 */
class CommentTest {

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    private User author;
    private Post post;

    @BeforeEach
    void setUp() {
        author = User.create("author@devlog.com", "password1234", "author", passwordEncoder);
        post = Post.create("제목", "본문", author, Set.of());
    }

    @Test
    @DisplayName("create()는 content/author/post를 그대로 세팅한다")
    void should_setFields_when_created() {
        // given
        String content = "좋은 글이네요";

        // when
        Comment comment = Comment.create(content, author, post);

        // then
        assertThat(comment.getContent()).isEqualTo(content);
        assertThat(comment.getAuthor()).isSameAs(author);
        assertThat(comment.getPost()).isSameAs(post);
    }

    @Test
    @DisplayName("update()는 content를 교체한다")
    void should_replaceContent_when_updated() {
        // given
        Comment comment = Comment.create("old content", author, post);

        // when
        comment.update("new content");

        // then
        assertThat(comment.getContent()).isEqualTo("new content");
    }

    @Test
    @DisplayName("update() 호출 전후에도 author/post는 동일한 인스턴스로 유지된다")
    void should_keepAuthorAndPost_when_updated() {
        // given
        Comment comment = Comment.create("content", author, post);
        User authorBefore = comment.getAuthor();
        Post postBefore = comment.getPost();

        // when
        comment.update("new content");

        // then
        assertThat(comment.getAuthor())
                .as("author는 updatable=false이므로 update로 바뀌어서는 안 된다")
                .isSameAs(authorBefore);
        assertThat(comment.getPost())
                .as("post는 updatable=false이므로 update로 바뀌어서는 안 된다")
                .isSameAs(postBefore);
    }

    @Test
    @DisplayName("isAuthoredBy()는 실제 작성자 id에는 true, 다른 id에는 false를 반환한다")
    void should_returnTrueOnlyForOwningUserId() throws Exception {
        // given
        // author.id는 자동 생성되므로 reflection으로 세팅해 isAuthoredBy의 동작만 격리해서 검증한다.
        setUserId(author, 42L);
        Comment comment = Comment.create("content", author, post);

        // when / then
        assertThat(comment.isAuthoredBy(42L)).isTrue();
        assertThat(comment.isAuthoredBy(99L)).isFalse();
    }

    private static void setUserId(User user, Long id) throws Exception {
        java.lang.reflect.Field idField = User.class.getDeclaredField("id");
        idField.setAccessible(true);
        idField.set(user, id);
    }
}
