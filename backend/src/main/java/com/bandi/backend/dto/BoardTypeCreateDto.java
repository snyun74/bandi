package com.bandi.backend.dto;

import lombok.Data;

/**
 * 게시판 유형(게시판) 개설 요청
 */
@Data
public class BoardTypeCreateDto {
    private String userId;
    private String boardTypeNm;    // 최대 50자
    private String boardTypeDesc;  // 최대 200자 (선택)
    private String voteUseYn;      // Y/N (기본 Y)
}
