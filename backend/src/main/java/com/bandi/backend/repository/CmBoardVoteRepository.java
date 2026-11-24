package com.bandi.backend.repository;

import com.bandi.backend.entity.common.CmBoardVote;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CmBoardVoteRepository extends JpaRepository<CmBoardVote, Long> {

    Optional<CmBoardVote> findByBoardNo(Long boardNo);

    boolean existsByBoardNo(Long boardNo);

    /** 투표 참여 시 동시 요청을 순서대로 처리하기 위한 행 잠금 (SELECT ... FOR UPDATE) */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM CmBoardVote v WHERE v.boardNo = :boardNo")
    Optional<CmBoardVote> findByBoardNoForUpdate(@Param("boardNo") Long boardNo);
}
