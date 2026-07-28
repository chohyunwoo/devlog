package com.devlog.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.devlog.config.JpaAuditingConfig;
import com.devlog.domain.Comment;
import com.devlog.domain.Post;
import com.devlog.domain.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceUnitUtil;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * CommentRepository 슬라이스 테스트.
 *
 * <p>@EntityGraph({"author"}) / JOIN FETCH 기반 쿼리와 post 필터·페이지네이션이
 * 실제 H2(MySQL 모드) 위에서 의도대로 동작하는지, fetch 전략이 회귀되지 않는지를 검증한다.
 *
 * <p>Comment/Post/User 엔티티의 @CreatedDate(nullable=false) 때문에 Auditing이
 * 꺼져 있으면 persist 자체가 실패하므로 JpaAuditingConfig를 import 한다.
 */
@DataJpaTest
@Import(JpaAuditingConfig.class)
class CommentRepositoryTest {

    @Autowired
    private CommentRepository commentRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Autowired
    private EntityManager em;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    private User persistUser(String email, String nickname) {
        return entityManager.persistFlushFind(
                User.create(email, "password1234", nickname, passwordEncoder));
    }

    private Post persistPost(String title, User author) {
        return entityManager.persistFlushFind(Post.create(title, "본문", author, Set.of()));
    }

    private Comment persistComment(String content, User author, Post post) {
        return entityManager.persistFlushFind(Comment.create(content, author, post));
    }

    @Nested
    @DisplayName("findByPost_Id(Long, Pageable)")
    class FindByPostId {

        @Test
        @DisplayName("특정 Post의 댓글만 필터링되어 반환된다")
        void should_returnOnlyCommentsOfGivenPost() {
            // given
            User author = persistUser("a@devlog.com", "authorA");
            Post postA = persistPost("postA", author);
            Post postB = persistPost("postB", author);
            persistComment("A-1", author, postA);
            persistComment("A-2", author, postA);
            persistComment("B-1", author, postB);

            // when
            Page<Comment> page = commentRepository.findByPost_Id(postA.getId(), PageRequest.of(0, 10));

            // then
            assertThat(page.getTotalElements()).isEqualTo(2);
            assertThat(page.getContent())
                    .extracting(Comment::getContent)
                    .containsExactlyInAnyOrder("A-1", "A-2");
        }

        @Test
        @DisplayName("댓글이 없는 Post를 조회하면 빈 페이지를 반환한다")
        void should_returnEmptyPage_when_postHasNoComments() {
            // given
            User author = persistUser("a@devlog.com", "authorA");
            Post post = persistPost("post", author);

            // when
            Page<Comment> page = commentRepository.findByPost_Id(post.getId(), PageRequest.of(0, 10));

            // then
            assertThat(page.isEmpty()).isTrue();
            assertThat(page.getTotalElements()).isZero();
        }

        @Test
        @DisplayName("@EntityGraph에 의해 author가 즉시 로딩되어 있다")
        void should_fetchAuthor_when_findByPostIdCalled() {
            // given
            User author = persistUser("a@devlog.com", "authorA");
            Post post = persistPost("post", author);
            persistComment("c1", author, post);
            entityManager.flush();
            entityManager.clear();

            // when
            Page<Comment> page = commentRepository.findByPost_Id(post.getId(), PageRequest.of(0, 10));

            // then
            Comment loaded = page.getContent().get(0);
            PersistenceUnitUtil unitUtil = em.getEntityManagerFactory().getPersistenceUnitUtil();
            assertThat(unitUtil.isLoaded(loaded, "author"))
                    .as("@EntityGraph(attributePaths={\"author\"})가 빠지면 LAZY 프록시로 남아 false가 된다")
                    .isTrue();
            assertThat(loaded.getAuthor().getEmail()).isEqualTo("a@devlog.com");
        }
    }

    @Nested
    @DisplayName("findDetailById(Long)")
    class FindDetailById {

        @Test
        @DisplayName("정상 조회 시 JOIN FETCH로 author가 즉시 로딩된 Comment를 반환한다")
        void should_returnCommentWithFetchedAuthor_when_idExists() {
            // given
            User author = persistUser("a@devlog.com", "authorA");
            Post post = persistPost("post", author);
            Comment saved = persistComment("c1", author, post);
            Long commentId = saved.getId();
            entityManager.flush();
            entityManager.clear();

            // when
            Optional<Comment> found = commentRepository.findDetailById(commentId);

            // then
            assertThat(found).isPresent();
            Comment loaded = found.get();
            PersistenceUnitUtil unitUtil = em.getEntityManagerFactory().getPersistenceUnitUtil();
            assertThat(unitUtil.isLoaded(loaded, "author"))
                    .as("JOIN FETCH c.author가 빠지면 author가 LAZY 프록시로 남아 false가 된다")
                    .isTrue();
            assertThat(loaded.getAuthor().getEmail()).isEqualTo("a@devlog.com");
            assertThat(loaded.getContent()).isEqualTo("c1");
        }

        @Test
        @DisplayName("존재하지 않는 id로 조회하면 Optional.empty()를 반환한다")
        void should_returnEmpty_when_idNotExists() {
            // given
            User author = persistUser("a@devlog.com", "authorA");
            Post post = persistPost("post", author);
            persistComment("c1", author, post);

            // when
            Optional<Comment> found = commentRepository.findDetailById(9_999_999L);

            // then
            assertThat(found).isEmpty();
        }
    }
}
