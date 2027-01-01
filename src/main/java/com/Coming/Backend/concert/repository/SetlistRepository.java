package com.Coming.Backend.concert.repository;

import com.Coming.Backend.concert.entity.Setlist;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface SetlistRepository extends JpaRepository<Setlist, Long> {

    List<Setlist> findByConcertId(Long concertId);

    // 트랜잭션 밖에서 불려도 조회 직후 커넥션을 반납하도록 자체 트랜잭션을 둔다
    @Transactional(readOnly = true)
    List<Setlist> findByConcertIdIn(List<Long> concertIds);

    // 트랜잭션 밖에서 불려도 조회 직후 커넥션을 반납하도록 자체 트랜잭션을 둔다
    @Transactional(readOnly = true)
    Optional<Setlist> findFirstByConcertIdOrderByCollectedAtDesc(Long concertId);

    Optional<Setlist> findBySetlistFmId(String setlistFmId);
}
