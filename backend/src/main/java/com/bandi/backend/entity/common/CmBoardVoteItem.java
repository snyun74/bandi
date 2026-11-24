package com.bandi.backend.entity.common;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/**
 * 공통) 게시판투표항목 (CM_BOARD_VOTE_ITEM)
 */
@Entity
@Table(name = "CM_BOARD_VOTE_ITEM")
@Getter
@Setter
public class CmBoardVoteItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "vote_item_no")
    private Long voteItemNo;

    @Column(name = "vote_no", nullable = false)
    private Long voteNo;

    @Column(name = "item_seq", nullable = false)
    private Integer itemSeq;

    @Column(name = "item_nm", length = 200, nullable = false)
    private String itemNm;

    // 득표수 (증가는 UPDATE ... SET vote_cnt = vote_cnt + 1 로만 처리)
    @Column(name = "vote_cnt", nullable = false)
    private Integer voteCnt = 0;

    @Column(name = "ins_dtime", length = 14, nullable = false)
    private String insDtime;

    @Column(name = "ins_id", length = 20, nullable = false)
    private String insId;

    @Column(name = "upd_dtime", length = 14, nullable = false)
    private String updDtime;

    @Column(name = "upd_id", length = 20, nullable = false)
    private String updId;
}
