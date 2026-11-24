package com.bandi.backend.repository;

import com.bandi.backend.entity.common.CmBoardVoteItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CmBoardVoteItemRepository extends JpaRepository<CmBoardVoteItem, Long> {

    List<CmBoardVoteItem> findByVoteNoOrderByItemSeqAsc(Long voteNo);

    /** 득표수 1 증가 (동시 투표에도 값이 어긋나지 않도록 DB에서 증가) */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE CmBoardVoteItem i SET i.voteCnt = i.voteCnt + 1, i.updDtime = :now, i.updId = :userId " +
            "WHERE i.voteItemNo = :voteItemNo AND i.voteNo = :voteNo")
    int increaseVoteCnt(@Param("voteNo") Long voteNo,
                        @Param("voteItemNo") Long voteItemNo,
                        @Param("now") String now,
                        @Param("userId") String userId);
}
