package com.bandi.backend.entity.common;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/**
 * 공통) 게시판투표참여 (CM_BOARD_VOTE_JOIN) - 선택한 항목당 1건
 */
@Entity
@Table(name = "CM_BOARD_VOTE_JOIN")
@Getter
@Setter
public class CmBoardVoteJoin {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "vote_join_no")
    private Long voteJoinNo;

    @Column(name = "vote_no", nullable = false)
    private Long voteNo;

    @Column(name = "vote_item_no", nullable = false)
    private Long voteItemNo;

    @Column(name = "user_id", length = 20, nullable = false)
    private String userId;

    @Column(name = "ins_dtime", length = 14, nullable = false)
    private String insDtime;

    @Column(name = "ins_id", length = 20, nullable = false)
    private String insId;

    @Column(name = "upd_dtime", length = 14, nullable = false)
    private String updDtime;

    @Column(name = "upd_id", length = 20, nullable = false)
    private String updId;
}
