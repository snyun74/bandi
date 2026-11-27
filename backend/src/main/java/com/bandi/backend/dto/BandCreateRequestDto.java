package com.bandi.backend.dto;

import lombok.Getter;
import lombok.Setter;
import java.util.List;

@Getter
@Setter
public class BandCreateRequestDto {
    private Long clanId;
    private String title;
    private String songTitle;
    private String artist;
    private String description;
    private boolean secret;
    private String password;
    private String userId;
    private List<String> sessions;
    private Long attachNo;
    private Long unionNo;   // 연합 합주방일 때만 (연합 채팅방 참여자만 생성·참여 가능)
}
