package com.bandi.backend.repository;

import com.bandi.backend.entity.common.CmBoardType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CmBoardTypeRepository extends JpaRepository<CmBoardType, Long> {

    // 사용 중인 게시판 유형 전체
    List<CmBoardType> findByBoardTypeStatCd(String boardTypeStatCd);

    /**
     * 게시판 유형별 최근 활동 수 (게시글 + 댓글, 기준일시 이후)
     * - 게시글: 정상(A) 상태
     * - 댓글: 정상 게시글에 달린 정상(A 또는 미지정) 댓글
     * 결과: [board_type_no, count]
     */
    @Query(value =
            "SELECT x.board_type_no, COUNT(*) AS cnt FROM ( " +
            "    SELECT b.board_type_no " +
            "      FROM cm_board b " +
            "     WHERE b.board_type_no IS NOT NULL " +
            "       AND b.board_stat_cd = 'A' " +
            "       AND b.ins_dtime >= :since " +
            "    UNION ALL " +
            "    SELECT b.board_type_no " +
            "      FROM cm_board_detail d " +
            "      JOIN cm_board b ON b.board_no = d.board_no " +
            "     WHERE b.board_type_no IS NOT NULL " +
            "       AND b.board_stat_cd = 'A' " +
            "       AND (d.reply_stat_cd = 'A' OR d.reply_stat_cd IS NULL) " +
            "       AND d.ins_dtime >= :since " +
            ") x GROUP BY x.board_type_no",
            nativeQuery = true)
    List<Object[]> countRecentActivityByBoardType(@Param("since") String since);
}
