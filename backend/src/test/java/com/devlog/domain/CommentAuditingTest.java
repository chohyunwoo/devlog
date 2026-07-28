package com.devlog.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.devlog.config.JpaAuditingConfig;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Comment의 JPA Auditing 동작에 대한 슬라이스 테스트.
 * AuditingEntityListener + @EnableJpaAuditing이 함께 동작해야 하므로,
 * @DataJpaTest에 JpaAuditingConfig를 추가로 import한다.
 */
@DataJpaTest
@Import(JpaAuditingConfig.class)
class CommentAuditingTest {

    @Autowired
    private TestEntityManager entityManager;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    private User persistAuthor(String email, String nickname) {
        User author = User.create(email, "password1234", nickname, passwordEncoder);
        return entityManager.persistFlushFind(author);
    }

    private Post persistPost(User author) {
        return entityManager.persistFlushFind(Post.create("제목", "본문", author, Set.of()));
    }

    @Test
    @DisplayName("Comment를 영속화하면 createdAt/updatedAt이 현재 시각 근처로 자동 세팅된다")
    void should_populateCreatedAtAndUpdatedAt_when_commentPersisted() {
        // given
        User author = persistAuthor("author@devlog.com", "author");
        Post post = persistPost(author);
        Comment comment = Comment.create("댓글 내용", author, post);

        // when
        Comment persisted = entityManager.persistFlushFind(comment);

        // then
        assertThat(persisted.getId()).isNotNull();
        assertThat(persisted.getCreatedAt())
                .as("@CreatedDate가 동작하지 않으면 null이 된다")
                .isNotNull()
                .isCloseTo(LocalDateTime.now(), within(5, ChronoUnit.SECONDS));
        assertThat(persisted.getUpdatedAt())
                .as("@LastModifiedDate가 동작하지 않으면 null이 된다")
                .isNotNull()
                .isCloseTo(LocalDateTime.now(), within(5, ChronoUnit.SECONDS));
    }

    @Test
    @DisplayName("update() 후 flush하면 updatedAt이 이전 값 이후로 갱신된다")
    void should_updateUpdatedAt_when_commentModified() throws Exception {
        // given
        User author = persistAuthor("author@devlog.com", "author");
        Post post = persistPost(author);
        Comment persisted = entityManager.persistFlushFind(Comment.create("old", author, post));
        LocalDateTime originalUpdatedAt = persisted.getUpdatedAt();
        Long commentId = persisted.getId();

        entityManager.clear();
        Thread.sleep(20);

        // when
        Comment loaded = entityManager.find(Comment.class, commentId);
        loaded.update("new");
        entityManager.flush();
        entityManager.clear();

        // then
        Comment reloaded = entityManager.find(Comment.class, commentId);
        assertThat(reloaded.getUpdatedAt())
                .as("@LastModifiedDate는 update flush 시점에 갱신되어야 한다")
                .isAfter(originalUpdatedAt);
        assertThat(reloaded.getContent()).isEqualTo("new");
    }

    @Test
    @DisplayName("update() 후에도 createdAt은 변경되지 않는다")
    void should_keepCreatedAt_when_commentModified() throws Exception {
        // given
        User author = persistAuthor("author@devlog.com", "author");
        Post post = persistPost(author);
        Comment persisted = entityManager.persistFlushFind(Comment.create("old", author, post));
        LocalDateTime originalCreatedAt = persisted.getCreatedAt();
        Long commentId = persisted.getId();

        entityManager.clear();
        Thread.sleep(20);

        // when
        Comment loaded = entityManager.find(Comment.class, commentId);
        loaded.update("new");
        entityManager.flush();
        entityManager.clear();

        // then
        Comment reloaded = entityManager.find(Comment.class, commentId);
        assertThat(reloaded.getCreatedAt())
                .as("createdAt은 updatable=false이므로 변경되어서는 안 된다")
                .isEqualTo(originalCreatedAt);
    }
}
