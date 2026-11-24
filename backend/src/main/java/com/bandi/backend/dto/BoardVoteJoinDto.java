package com.bandi.backend.dto;

import lombok.Data;

import java.util.List;

/**
 * 투표 참여 요청
 */
@Data
public class BoardVoteJoinDto {
    private String userId;
    private List<Long> voteItemNos;   // 단일 선택: 1개, 복수 선택: 1개 이상
}
