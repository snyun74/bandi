package com.bandi.backend.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * 투표 조회 응답
 * - 결과 공개 규칙: 투표에 참여했거나 종료된 경우에만 항목별 득표(voteCnt)·참여자 공개
 * - 그 외에는 참여 인원(totalVoters)과 종료 일시만 공개
 */
@Data
@Builder
public class BoardVoteDto {
    private Long voteNo;
    private Long boardNo;
    private String voteTitle;
    private String multiSelYn;
    private String anonYn;
    private String voteEndDtime;
    private boolean ended;          // 종료 여부 (서버 시각 기준)
    private boolean participated;   // 요청 사용자 참여 여부
    private boolean resultVisible;  // 항목별 결과 공개 여부
    private long totalVoters;       // 참여 인원
    private List<Long> myItemNos;   // 내가 선택한 항목
    private List<Item> items;

    @Data
    @Builder
    public static class Item {
        private Long voteItemNo;
        private Integer itemSeq;
        private String itemNm;
        private Integer voteCnt;            // 결과 비공개 시 null
        private List<String> voterNickNms;  // 공개 투표 + 결과 공개 시에만
    }
}
