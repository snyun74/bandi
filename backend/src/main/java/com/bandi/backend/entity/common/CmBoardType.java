package com.bandi.backend.entity.common;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/**
 * 공통) 게시판유형 (CM_BOARD_TYPE)
 * - 사용자가 직접 개설하는 게시판 단위
 */
@Entity
@Table(name = "CM_BOARD_TYPE")
@Getter
@Setter
public class CmBoardType {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "board_type_no")
    private Long boardTypeNo;

    @Column(name = "board_type_nm", length = 50, nullable = false)
    private String boardTypeNm;

    @Column(name = "board_type_desc", length = 200)
    private String boardTypeDesc;

    @Column(name = "sort_seq", nullable = false)
    private Integer sortSeq;

    // 메인화면노출여부 (Y:노출, N:미노출)
    @Column(name = "main_disp_yn", length = 1, nullable = false)
    private String mainDispYn;

    // 투표기능사용여부 (Y:사용, N:미사용)
    @Column(name = "vote_use_yn", length = 1, nullable = false)
    private String voteUseYn;

    // 게시판유형상태코드 (BD004)
    @Column(name = "board_type_stat_cd", length = 20, nullable = false)
    private String boardTypeStatCd;

    // 게시판개설자ID (공식 게시판은 기본값 'ADMIN')
    @Column(name = "create_user_id", length = 20, nullable = false)
    private String createUserId;

    // 게시판구분코드 (OFFICIAL:공식, USER:유저개설)
    @Column(name = "board_catg_cd", length = 20, nullable = false)
    private String boardCatgCd;

    // 게시판즐겨찾기(구독)수
    @Column(name = "subs_cnt", nullable = false)
    private Integer subsCnt = 0;

    @Column(name = "ins_dtime", length = 14, nullable = false)
    private String insDtime;

    @Column(name = "ins_id", length = 20, nullable = false)
    private String insId;

    @Column(name = "upd_dtime", length = 14, nullable = false)
    private String updDtime;

    @Column(name = "upd_id", length = 20, nullable = false)
    private String updId;
}
