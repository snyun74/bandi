package com.bandi.backend.entity.common;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/**
 * 공통) 게시판투표 (CM_BOARD_VOTE) - 게시글당 1개
 */
@Entity
@Table(name = "CM_BOARD_VOTE")
@Getter
@Setter
public class CmBoardVote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "vote_no")
    private Long voteNo;

    @Column(name = "board_no", nullable = false)
    private Long boardNo;

    @Column(name = "vote_title", length = 200, nullable = false)
    private String voteTitle;

    // 복수선택여부 (N:단일, Y:복수)
    @Column(name = "multi_sel_yn", length = 1, nullable = false)
    private String multiSelYn;

    // 익명투표여부 (Y:익명, N:공개)
    @Column(name = "anon_yn", length = 1, nullable = false)
    private String anonYn;

    // 투표종료일시 (YYYYMMDDHH24MISS)
    @Column(name = "vote_end_dtime", length = 14)
    private String voteEndDtime;

    // 투표상태코드 (BD004)
    @Column(name = "vote_stat_cd", length = 20, nullable = false)
    private String voteStatCd;

    @Column(name = "ins_dtime", length = 14, nullable = false)
    private String insDtime;

    @Column(name = "ins_id", length = 20, nullable = false)
    private String insId;

    @Column(name = "upd_dtime", length = 14, nullable = false)
    private String updDtime;

    @Column(name = "upd_id", length = 20, nullable = false)
    private String updId;
}
