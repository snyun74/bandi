package com.bandi.backend.dto;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CommunityBoardCreateDto {
    private Long boardNo; // For update if needed, typically null on create
    private String boardTypeFg;   // (구) 자유/초보자 구분 - 신규 작성 시 미사용
    private Long boardTypeNo;     // 게시판 유형 번호 (CM_BOARD_TYPE)
    private BoardVoteCreateDto vote; // 첨부 투표 (선택, 투표 사용 게시판만 / 작성 시에만 등록 가능)
    private String title;
    private String content;
    private String userId;
    private String youtubeUrl;
    private String maskingYn;
    private Boolean deleteFile;
}
