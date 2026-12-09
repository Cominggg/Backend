package com.Coming.Backend.post.repository;

import com.Coming.Backend.concert.entity.ConcertStatus;
import com.Coming.Backend.post.entity.EntityType;
import com.Coming.Backend.post.entity.Post;
import com.Coming.Backend.post.entity.PostCategory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PostRepository extends JpaRepository<Post, Long> {

    /**
     * 본문 사진의 연결 계획(plan)과 반영(apply) 사이에 같은 게시글의 다른 수정·삭제가 끼지 않도록 행을 잠근다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Post p WHERE p.id = :id")
    Optional<Post> findByIdForUpdate(@Param("id") Long id);

    @Query("SELECT p FROM Post p WHERE (:category IS NULL OR p.category = :category) ORDER BY p.createdAt DESC")
    Page<Post> findPosts(@Param("category") PostCategory category, Pageable pageable);

    @Query("SELECT p FROM Post p WHERE p.createdAt >= :since ORDER BY p.recommendCount DESC, p.createdAt DESC")
    List<Post> findPopularPosts(@Param("since") LocalDateTime since, Pageable pageable);

    @Query("SELECT p FROM Post p WHERE p.recommendCount >= :threshold ORDER BY p.createdAt DESC")
    Page<Post> findPopularBoard(@Param("threshold") long threshold, Pageable pageable);

    @Modifying
    @Query("UPDATE Post p SET p.viewCount = p.viewCount + 1 WHERE p.id = :id")
    void incrementViewCount(@Param("id") Long id);

    @Modifying
    @Query("UPDATE Post p SET p.recommendCount = p.recommendCount + 1 WHERE p.id = :id")
    void incrementRecommendCount(@Param("id") Long id);

    @Modifying
    @Query("UPDATE Post p SET p.recommendCount = p.recommendCount - 1 WHERE p.id = :id")
    void decrementRecommendCount(@Param("id") Long id);

    /**
     * 게시글 작성자 id만 조회한다. 본문(jsonb)까지 읽지 않으려고 엔티티 대신 쓴다.
     */
    @Query("SELECT p.userId FROM Post p WHERE p.id = :id")
    Optional<Long> findUserIdById(@Param("id") Long id);

    @Query("SELECT p.recommendCount FROM Post p WHERE p.id = :id")
    Long findRecommendCountById(@Param("id") Long id);

    @Modifying
    @Query("UPDATE Post p SET p.commentCount = p.commentCount + 1 WHERE p.id = :id")
    void incrementCommentCount(@Param("id") Long id);

    @Modifying
    @Query("UPDATE Post p SET p.commentCount = p.commentCount - 1 WHERE p.id = :id AND p.commentCount > 0")
    void decrementCommentCount(@Param("id") Long id);

    /**
     * RELEASE 조회 시, 해당 릴리즈에 속한 트랙(Track.releaseGroupId)이 태그된 게시글도 함께 포함한다.
     * 트랙 앵커가 앨범 상세 페이지로 귀결되는 구조(`/releases/{releaseGroupId}#track-{id}`)이므로,
     * 트랙을 언급한 글도 해당 앨범의 관련 게시글로 노출되어야 사용자에게 자연스럽다.
     */
    @Query("""
            SELECT p FROM Post p
            WHERE p.id IN (
                SELECT t.postId FROM PostEntityTag t
                WHERE (t.entityType = :entityType AND t.entityId = :entityId)
                   OR (:entityType = com.Coming.Backend.post.entity.EntityType.RELEASE
                        AND t.entityType = com.Coming.Backend.post.entity.EntityType.TRACK
                        AND t.entityId IN (SELECT tr.id FROM Track tr WHERE tr.releaseGroupId = :entityId))
            )
            """)
    Page<Post> findByEntityTag(@Param("entityType") EntityType entityType, @Param("entityId") Long entityId, Pageable pageable);

    @Query("""
            SELECT p FROM Post p
            WHERE LOWER(p.title) LIKE :q ESCAPE '\\' OR LOWER(p.contentText) LIKE :q ESCAPE '\\'
            OR p.id IN (
                SELECT t.postId FROM PostEntityTag t
                WHERE (t.entityType = com.Coming.Backend.post.entity.EntityType.ARTIST
                        AND t.entityId IN (SELECT a.id FROM Artist a WHERE LOWER(a.name) LIKE :q ESCAPE '\\'))
                   OR (t.entityType = com.Coming.Backend.post.entity.EntityType.CONCERT
                        AND t.entityId IN (SELECT c.id FROM Concert c WHERE LOWER(c.title) LIKE :q ESCAPE '\\' AND c.status NOT IN :hidden))
                   OR (t.entityType = com.Coming.Backend.post.entity.EntityType.RELEASE
                        AND t.entityId IN (SELECT r.id FROM ReleaseGroup r WHERE LOWER(r.title) LIKE :q ESCAPE '\\'))
                   OR (t.entityType = com.Coming.Backend.post.entity.EntityType.TRACK
                        AND t.entityId IN (SELECT tr.id FROM Track tr WHERE LOWER(tr.title) LIKE :q ESCAPE '\\'))
            )
            ORDER BY p.createdAt DESC
            """)
    Page<Post> searchPosts(@Param("q") String q, @Param("hidden") Collection<ConcertStatus> hidden, Pageable pageable);
}
