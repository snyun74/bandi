package com.bandi.backend.dto;

import lombok.Builder;
import lombok.Data;

/**
 * 게시판 유형 응답
 * - 목록/TOP5에서는 화면 성능을 위해 이름·설명 등 CM_BOARD_TYPE 값만 내려준다.
 */
@Data
@Builder
public class BoardTypeDto {
    private Long boardTypeNo;
    private String boardTypeNm;
    private String boardTypeDesc;
    private String voteUseYn;
    private String mainDispYn;
    private Integer popularRank;   // 최근 1개월 활동 기준 전체 순위 (1부터)
    private String insId;          // 등록 ID
    private String createUserId;   // 게시판 개설자 ID
    private String boardCatgCd;    // 게시판 구분 (OFFICIAL:공식, USER:유저개설)
    private Integer subsCnt;       // 즐겨찾기(구독) 수
    private String ownerNickNm;    // 개설자 닉네임 (상세 조회 시에만)
    private String insDtime;
}
