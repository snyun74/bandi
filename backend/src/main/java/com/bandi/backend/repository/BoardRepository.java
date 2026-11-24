package com.bandi.backend.repository;

import com.bandi.backend.dto.CommunityBoardListDto;
import com.bandi.backend.entity.common.Board;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BoardRepository extends JpaRepository<Board, Long> {

        /** (구) 자유/초보자 구분(BOARD_TYPE_FG) 기준 목록 - 하위 호환용 */
        @Query("SELECT new com.bandi.backend.dto.CommunityBoardListDto(" +
                        "b.boardNo, " +
                        "b.boardTypeFg, " +
                        "b.title, " +
                        "b.insDtime, " +
                        "b.writerUserId, " +
                        "(CASE WHEN b.maskingYn = 'Y' THEN '익명' ELSE u.userNickNm END), " +
                        "(SELECT COUNT(bl) FROM BoardLike bl WHERE bl.boardNo = b.boardNo), " +
                        "(SELECT COUNT(bd) FROM BoardDetail bd WHERE bd.boardNo = b.boardNo), " +
                        "(CASE WHEN (SELECT COUNT(bl2) FROM BoardLike bl2 WHERE bl2.boardNo = b.boardNo AND bl2.userId = :userId) > 0 THEN true ELSE false END), " +
                        "b.maskingYn) "
                        +
                        "FROM Board b " +
                        "LEFT JOIN com.bandi.backend.entity.member.User u ON b.writerUserId = u.userId " +
                        "WHERE b.boardTypeFg = :boardTypeFg AND b.boardStatCd = 'A' " +
                        "AND (:userId = '' OR b.writerUserId NOT IN (SELECT cb.blockUserId FROM CmBlock cb WHERE cb.userId = :userId)) " +
                        "ORDER BY b.insDtime DESC")
        Page<CommunityBoardListDto> findBoardList(@Param("boardTypeFg") String boardTypeFg,
                        @Param("userId") String userId,
                        Pageable pageable);

        /**
         * 게시판 유형(BOARD_TYPE_NO)별 게시글 목록
         * - 고정글(PIN_YN='Y') 우선, 최신순 (IDX_CM_BOARD_TYPE_STAT 활용)
         * - keyword: 제목 검색 (keywordPattern 은 서비스에서 '!' 로 이스케이프한 LIKE 패턴)
         */
        @Query(value = "SELECT new com.bandi.backend.dto.CommunityBoardListDto(" +
                        "b.boardNo, " +
                        "b.boardTypeFg, " +
                        "b.title, " +
                        "b.insDtime, " +
                        "b.writerUserId, " +
                        "(CASE WHEN b.maskingYn = 'Y' THEN '익명' ELSE u.userNickNm END), " +
                        "(SELECT COUNT(bl) FROM BoardLike bl WHERE bl.boardNo = b.boardNo), " +
                        "(SELECT COUNT(bd) FROM BoardDetail bd WHERE bd.boardNo = b.boardNo), " +
                        "(CASE WHEN (SELECT COUNT(bl2) FROM BoardLike bl2 WHERE bl2.boardNo = b.boardNo AND bl2.userId = :userId) > 0 THEN true ELSE false END), " +
                        "b.maskingYn, " +
                        "b.boardTypeNo, " +
                        "t.boardTypeNm, " +
                        "b.viewCnt, " +
                        "b.pinYn, " +
                        "(SELECT v.voteEndDtime FROM CmBoardVote v WHERE v.boardNo = b.boardNo)) " +
                        "FROM Board b " +
                        "LEFT JOIN com.bandi.backend.entity.member.User u ON b.writerUserId = u.userId " +
                        "LEFT JOIN CmBoardType t ON b.boardTypeNo = t.boardTypeNo " +
                        "WHERE b.boardTypeNo = :boardTypeNo AND b.boardStatCd = 'A' " +
                        "AND (:keyword = '' OR LOWER(b.title) LIKE :keywordPattern ESCAPE '!') " +
                        "AND (:userId = '' OR b.writerUserId NOT IN (SELECT cb.blockUserId FROM CmBlock cb WHERE cb.userId = :userId)) " +
                        "ORDER BY CASE WHEN b.pinYn = 'Y' THEN 0 ELSE 1 END, b.insDtime DESC",
                countQuery = "SELECT COUNT(b) FROM Board b " +
                        "WHERE b.boardTypeNo = :boardTypeNo AND b.boardStatCd = 'A' " +
                        "AND (:keyword = '' OR LOWER(b.title) LIKE :keywordPattern ESCAPE '!') " +
                        "AND (:userId = '' OR b.writerUserId NOT IN (SELECT cb.blockUserId FROM CmBlock cb WHERE cb.userId = :userId))")
        Page<CommunityBoardListDto> findBoardListByType(@Param("boardTypeNo") Long boardTypeNo,
                        @Param("keyword") String keyword,
                        @Param("keywordPattern") String keywordPattern,
                        @Param("userId") String userId,
                        Pageable pageable);

        /** 인기 게시글 (좋아요순) - 게시판명 포함 */
        @Query("SELECT new com.bandi.backend.dto.CommunityBoardListDto(" +
                        "b.boardNo, " +
                        "b.boardTypeFg, " +
                        "b.title, " +
                        "b.insDtime, " +
                        "b.writerUserId, " +
                        "(CASE WHEN b.maskingYn = 'Y' THEN '익명' ELSE u.userNickNm END), " +
                        "(SELECT COUNT(bl) FROM BoardLike bl WHERE bl.boardNo = b.boardNo), " +
                        "(SELECT COUNT(bd) FROM BoardDetail bd WHERE bd.boardNo = b.boardNo), " +
                        "(CASE WHEN (SELECT COUNT(bl2) FROM BoardLike bl2 WHERE bl2.boardNo = b.boardNo AND bl2.userId = :userId) > 0 THEN true ELSE false END), " +
                        "b.maskingYn, " +
                        "b.boardTypeNo, " +
                        "t.boardTypeNm, " +
                        "b.viewCnt, " +
                        "b.pinYn, " +
                        "(SELECT v.voteEndDtime FROM CmBoardVote v WHERE v.boardNo = b.boardNo)) " +
                        "FROM Board b " +
                        "LEFT JOIN com.bandi.backend.entity.member.User u ON b.writerUserId = u.userId " +
                        "LEFT JOIN CmBoardType t ON b.boardTypeNo = t.boardTypeNo " +
                        "WHERE b.boardStatCd = 'A' " +
                        "AND (:userId = '' OR b.writerUserId NOT IN (SELECT cb.blockUserId FROM CmBlock cb WHERE cb.userId = :userId)) " +
                        "ORDER BY (SELECT COUNT(bl) FROM BoardLike bl WHERE bl.boardNo = b.boardNo) DESC")
        List<CommunityBoardListDto> findHotBoardList(@Param("userId") String userId, Pageable pageable);

        /** 최근 게시글 (전체 게시판) - 게시판명 포함 */
        @Query("SELECT new com.bandi.backend.dto.CommunityBoardListDto(" +
                        "b.boardNo, " +
                        "b.boardTypeFg, " +
                        "b.title, " +
                        "b.insDtime, " +
                        "b.writerUserId, " +
                        "(CASE WHEN b.maskingYn = 'Y' THEN '익명' ELSE u.userNickNm END), " +
                        "(SELECT COUNT(bl) FROM BoardLike bl WHERE bl.boardNo = b.boardNo), " +
                        "(SELECT COUNT(bd) FROM BoardDetail bd WHERE bd.boardNo = b.boardNo), " +
                        "(CASE WHEN (SELECT COUNT(bl2) FROM BoardLike bl2 WHERE bl2.boardNo = b.boardNo AND bl2.userId = :userId) > 0 THEN true ELSE false END), " +
                        "b.maskingYn, " +
                        "b.boardTypeNo, " +
                        "t.boardTypeNm, " +
                        "b.viewCnt, " +
                        "b.pinYn, " +
                        "(SELECT v.voteEndDtime FROM CmBoardVote v WHERE v.boardNo = b.boardNo)) " +
                        "FROM Board b " +
                        "LEFT JOIN com.bandi.backend.entity.member.User u ON b.writerUserId = u.userId " +
                        "LEFT JOIN CmBoardType t ON b.boardTypeNo = t.boardTypeNo " +
                        "WHERE b.boardStatCd = 'A' " +
                        "AND (:userId = '' OR b.writerUserId NOT IN (SELECT cb.blockUserId FROM CmBlock cb WHERE cb.userId = :userId)) " +
                        "ORDER BY b.insDtime DESC")
        Page<CommunityBoardListDto> findRecentBoardList(@Param("userId") String userId, Pageable pageable);

        @Query("SELECT b FROM Board b WHERE b.boardTypeFg = :boardTypeFg AND (b.boardStatCd = 'A' OR b.boardStatCd IS NULL) ORDER BY b.boardNo DESC")
        List<Board> findTopByBoardType(@Param("boardTypeFg") String boardTypeFg, Pageable pageable);

        @Query("SELECT b FROM Board b WHERE (b.boardStatCd = 'A' OR b.boardStatCd IS NULL) ORDER BY b.boardNo DESC")
        List<Board> findTopRecent(Pageable pageable);

        /** 조회수 1 증가 (정상 게시글만) */
        @Modifying
        @Query("UPDATE Board b SET b.viewCnt = b.viewCnt + 1 WHERE b.boardNo = :boardNo AND b.boardStatCd = 'A'")
        int increaseViewCnt(@Param("boardNo") Long boardNo);
}
