package com.bandi.backend.dto;

import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 밴드 연합 요청/응답 DTO 모음
 */
public class UnionDto {

    // ===================== 요청 =====================

    /** 연합 생성 요청 */
    @Data
    @NoArgsConstructor
    public static class CreateRequest {
        private String userId;
        private Long cnNo;               // 요청 밴드 (요청자가 밴드장·간부인 밴드)
        private String unionNm;
        private String unionDesc;
        private List<Long> targetCnNos;  // 함께할 밴드 (여러 개)
    }

    /** 기존 연합에 밴드 추가 요청 */
    @Data
    @NoArgsConstructor
    public static class AddBandsRequest {
        private String userId;
        private Long cnNo;               // 요청자의 밴드 (연합에 승인된 밴드)
        private List<Long> targetCnNos;
    }

    /** 승인 / 거절 / 나가기 / 요청 취소 / 해산 공통 */
    @Data
    @NoArgsConstructor
    public static class ActionRequest {
        private String userId;
        private Long cnNo;               // 처리하는 밴드
        private Long targetCnNo;         // 요청 취소 대상 밴드 (없으면 연합 요청 전체 취소)
    }

    /** 멤버 초대 */
    @Data
    @NoArgsConstructor
    public static class InviteRequest {
        private String userId;
        private List<String> targetUserIds;
    }

    /** 채팅방에서 내보내기 */
    @Data
    @NoArgsConstructor
    public static class KickRequest {
        private String userId;
        private String targetUserId;
    }

    // ===================== 응답 =====================

    /** 연합에 속한 밴드와 승인 상태 */
    @Data
    @Builder
    public static class BandStatus {
        private Long cnNo;
        private String cnNm;
        private String apprStatCd;       // RQ, CN, RJ, RC, LV
        private boolean owner;           // 연합 요청 밴드 여부
    }

    /** 밴드 상세 '밴드 연합' 영역 카드 / 연합 채팅방 상단 정보 */
    @Data
    @Builder
    public static class Summary {
        private Long unionNo;
        private String unionNm;
        private String unionDesc;
        private String unionStatCd;      // R, A, D
        private Long ownerCnNo;
        private String ownerCnNm;
        private Long grpChatNo;
        private List<BandStatus> bands;  // 승인(CN) + 대기(RQ) 밴드
        private long chatMemberCnt;
        private long unionJamCnt;
        // 조회한 밴드/사용자 기준 정보
        private String myBandApprStatCd; // 조회 밴드의 승인 상태
        private Long myCnNo;             // 채팅방 참여 소속 밴드 (채팅방 기준 조회 시)
        private boolean chatMember;      // 사용자가 연합 채팅방 참여자인지
        private boolean officer;         // 사용자가 조회 밴드(또는 채팅 소속 밴드)의 밴드장·간부인지
        private boolean ownerBandOfficer;// 연합 요청 밴드의 밴드장·간부인지 (해산·전체 취소 권한)
    }

    /** 받은 / 보낸 연합 요청 */
    @Data
    @Builder
    public static class RequestItem {
        private Long unionNo;
        private String unionNm;
        private String unionDesc;
        private String unionStatCd;
        private Long requestCnNo;        // 요청한 밴드
        private String requestCnNm;
        private String requestUserNickNm;
        private String requestDtime;
        private String apprStatCd;       // 이 밴드에 대한 처리 상태
        private List<BandStatus> bands;
    }

    /** 밴드 검색 결과 (연합 요청 대상) */
    @Data
    @Builder
    public static class BandCandidate {
        private Long cnNo;
        private String cnNm;
        private long memberCnt;
        private String unionApprStatCd;  // 대상 연합에서의 상태 (밴드 추가 시)
    }

    /** 연합 채팅방 참여자 */
    @Data
    @Builder
    public static class Member {
        private String userId;
        private String userNickNm;
        private String profileUrl;
        private Long cnNo;
        private String cnNm;
        private String chatRoleCd;       // OWNER, MEMBER
        private boolean officer;         // 소속 밴드의 밴드장·간부
        private boolean kickable;        // 요청자가 내보낼 수 있는지
    }

    /** 초대 후보 (초대하는 사람의 소속 밴드 밴드원) */
    @Data
    @Builder
    public static class InviteCandidate {
        private String userId;
        private String userNickNm;
        private String profileUrl;
        private String roleNm;           // 밴드장 / 간부 / 멤버
        private String status;           // NONE(초대 가능), IN_CHAT(참여 중), IN_CHAT_OTHER(다른 밴드로 참여 중)
        private String otherCnNm;        // 다른 밴드로 참여 중일 때 그 밴드명
    }
}
