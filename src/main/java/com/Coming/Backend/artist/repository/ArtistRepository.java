package com.Coming.Backend.artist.repository;

import com.Coming.Backend.artist.entity.Artist;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ArtistRepository extends JpaRepository<Artist, Long> {

    boolean existsByMbid(String mbid);

    Optional<Artist> findByMbid(String mbid);

    // ── name 검색 (alias 포함) ──────────────────────────────────────────────

    @Query(
            value = """
                    SELECT DISTINCT a FROM Artist a
                    WHERE LOWER(a.name) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                       OR LOWER(a.sortName) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                       OR a.id IN (
                           SELECT al.artistId FROM ArtistAlias al
                           WHERE LOWER(al.name) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                       )
                    """,
            countQuery = """
                    SELECT COUNT(DISTINCT a) FROM Artist a
                    WHERE LOWER(a.name) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                       OR LOWER(a.sortName) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                       OR a.id IN (
                           SELECT al.artistId FROM ArtistAlias al
                           WHERE LOWER(al.name) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                       )
                    """
    )
    Page<Artist> findByNameOrAliasContainingIgnoreCase(@Param("name") String name, Pageable pageable);

    @Query(
            value = """
                    SELECT DISTINCT a FROM Artist a
                    WHERE a.isComing = :isComing
                      AND (LOWER(a.name) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                           OR LOWER(a.sortName) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                           OR a.id IN (
                               SELECT al.artistId FROM ArtistAlias al
                               WHERE LOWER(al.name) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                           ))
                    """,
            countQuery = """
                    SELECT COUNT(DISTINCT a) FROM Artist a
                    WHERE a.isComing = :isComing
                      AND (LOWER(a.name) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                           OR LOWER(a.sortName) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                           OR a.id IN (
                               SELECT al.artistId FROM ArtistAlias al
                               WHERE LOWER(al.name) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                           ))
                    """
    )
    Page<Artist> findByIsComingAndNameOrAliasContainingIgnoreCase(
            @Param("isComing") boolean isComing,
            @Param("name") String name,
            Pageable pageable);

    @Query(
            value = """
                    SELECT DISTINCT a FROM Artist a
                    WHERE a.id IN :ids
                      AND (LOWER(a.name) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                           OR LOWER(a.sortName) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                           OR a.id IN (
                               SELECT al.artistId FROM ArtistAlias al
                               WHERE LOWER(al.name) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                           ))
                    """,
            countQuery = """
                    SELECT COUNT(DISTINCT a) FROM Artist a
                    WHERE a.id IN :ids
                      AND (LOWER(a.name) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                           OR LOWER(a.sortName) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                           OR a.id IN (
                               SELECT al.artistId FROM ArtistAlias al
                               WHERE LOWER(al.name) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                           ))
                    """
    )
    Page<Artist> findByIdInAndNameOrAliasContainingIgnoreCase(
            @Param("ids") List<Long> ids,
            @Param("name") String name,
            Pageable pageable);

    @Query(
            value = """
                    SELECT DISTINCT a FROM Artist a
                    WHERE a.isComing = :isComing
                      AND a.id IN :ids
                      AND (LOWER(a.name) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                           OR LOWER(a.sortName) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                           OR a.id IN (
                               SELECT al.artistId FROM ArtistAlias al
                               WHERE LOWER(al.name) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                           ))
                    """,
            countQuery = """
                    SELECT COUNT(DISTINCT a) FROM Artist a
                    WHERE a.isComing = :isComing
                      AND a.id IN :ids
                      AND (LOWER(a.name) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                           OR LOWER(a.sortName) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                           OR a.id IN (
                               SELECT al.artistId FROM ArtistAlias al
                               WHERE LOWER(al.name) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                           ))
                    """
    )
    Page<Artist> findByIsComingAndIdInAndNameOrAliasContainingIgnoreCase(
            @Param("isComing") boolean isComing,
            @Param("ids") List<Long> ids,
            @Param("name") String name,
            Pageable pageable);

    // ── name 없음 (파생 쿼리) ────────────────────────────────────────────────

    Page<Artist> findByIsComing(boolean isComing, Pageable pageable);

    Page<Artist> findAllByIdIn(List<Long> ids, Pageable pageable);

    Page<Artist> findByIsComingAndIdIn(boolean isComing, List<Long> ids, Pageable pageable);

    // ── followerCount 정렬 (집계 쿼리) ──────────────────────────────────────

    /**
     * name·isComing·ids 필터를 조합해 팔로워 수 순으로 아티스트를 조회한다.
     * followerCount는 Artist 엔티티 필드가 아니라 Pageable로 정렬을 위임할 수 없어 전용 쿼리로 처리한다.
     */
    @Query(value = """
            SELECT a FROM Artist a
            LEFT JOIN UserFollowArtist ufa ON ufa.artistId = a.id
            WHERE (:hasName = false OR (
                LOWER(a.name) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                OR LOWER(a.sortName) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                OR a.id IN (
                    SELECT al.artistId FROM ArtistAlias al
                    WHERE LOWER(al.name) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                )
            ))
            AND (:isComing IS NULL OR a.isComing = :isComing)
            AND (:ids IS NULL OR a.id IN :ids)
            GROUP BY a.id
            ORDER BY (CASE WHEN :descending = true THEN -COUNT(ufa) ELSE COUNT(ufa) END) ASC, a.id ASC
            """,
            countQuery = """
            SELECT COUNT(a) FROM Artist a
            WHERE (:hasName = false OR (
                LOWER(a.name) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                OR LOWER(a.sortName) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                OR a.id IN (
                    SELECT al.artistId FROM ArtistAlias al
                    WHERE LOWER(al.name) LIKE LOWER(CONCAT('%', :name, '%')) ESCAPE '\\'
                )
            ))
            AND (:isComing IS NULL OR a.isComing = :isComing)
            AND (:ids IS NULL OR a.id IN :ids)
            """)
    Page<Artist> findAllOrderByFollowerCount(@Param("hasName") boolean hasName,
                                              @Param("name") String name,
                                              @Param("isComing") Boolean isComing,
                                              @Param("ids") List<Long> ids,
                                              @Param("descending") boolean descending,
                                              Pageable pageable);
}
