package com.bandi.backend.repository;

import com.bandi.backend.entity.common.CmBoardVoteJoin;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CmBoardVoteJoinRepository extends JpaRepository<CmBoardVoteJoin, Long> {

    boolean existsByVoteNoAndUserId(Long voteNo, String userId);

    List<CmBoardVoteJoin> findByVoteNoAndUserId(Long voteNo, String userId);

    List<CmBoardVoteJoin> findByVoteNo(Long voteNo);

    /** 참여 인원 (복수 선택도 1명으로 계산) */
    @Query("SELECT COUNT(DISTINCT j.userId) FROM CmBoardVoteJoin j WHERE j.voteNo = :voteNo")
    long countDistinctUsers(@Param("voteNo") Long voteNo);
}
