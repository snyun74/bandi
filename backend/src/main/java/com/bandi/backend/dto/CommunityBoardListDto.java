package com.bandi.backend.dto;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Builder
@lombok.AllArgsConstructor
@lombok.NoArgsConstructor
public class CommunityBoardListDto {
    private Long boardNo;
    private String boardTypeFg;
    private String title;
    private String regDate;
    private String writerUserId;
    private String userNickNm;
    private Long likeCnt;
    private Long commentCnt;
    private Boolean isLiked;
    private String maskingYn;

    // 게시판 유형 개편 추가 항목
    private Long boardTypeNo;
    private String boardTypeNm;
    private Integer viewCnt;
    private String pinYn;
    private String voteEndDtime;   // 투표가 있는 글이면 종료 일시 (없으면 null)

    /** 기존 JPQL 생성자 호환용 (게시판 유형 정보 없음) */
    public CommunityBoardListDto(Long boardNo, String boardTypeFg, String title, String regDate,
                                 String writerUserId, String userNickNm, Long likeCnt, Long commentCnt,
                                 Boolean isLiked, String maskingYn) {
        this(boardNo, boardTypeFg, title, regDate, writerUserId, userNickNm, likeCnt, commentCnt,
                isLiked, maskingYn, null, null, null, null, null);
    }
}
