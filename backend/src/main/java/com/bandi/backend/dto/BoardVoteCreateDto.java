package com.bandi.backend.dto;

import lombok.Data;

import java.util.List;

/**
 * 게시글 작성 시 첨부하는 투표
 */
@Data
public class BoardVoteCreateDto {
    private String voteTitle;      // 최대 200자
    private String multiSelYn;     // Y: 복수 선택, N: 단일 선택 (기본 N)
    private String anonYn;         // Y: 익명, N: 공개 (기본 Y)
    private String voteEndDtime;   // 종료 일시 YYYYMMDDHHMM(SS) - 필수, 1시간 뒤 ~ 30일 뒤
    private List<String> items;    // 항목 2~10개, 각 200자 이내
}
