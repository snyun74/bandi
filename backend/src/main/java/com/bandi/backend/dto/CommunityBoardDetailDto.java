package com.bandi.backend.dto;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import java.util.List;

@Getter
@Setter
@Builder
public class CommunityBoardDetailDto {
    private Long boardNo;
    private String boardTypeFg;
    private String title;
    private String content;
    private String writerUserId;
    private String userNickNm;
    private String regDate;
    private Long likeCnt;
    private Boolean isLiked;
    private Long scrapCnt;
    private Boolean isScrapped;
    private String youtubeUrl;
    private String attachFilePath;
    private String maskingYn;
    private Long boardTypeNo;
    private String boardTypeNm;
    private Integer viewCnt;
    private List<CommunityBoardCommentDto> comments;
}
