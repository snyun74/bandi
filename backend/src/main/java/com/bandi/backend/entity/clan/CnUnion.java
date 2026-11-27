package com.bandi.backend.entity.clan;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/**
 * 밴드) 밴드 연합 마스터 (CN_UNION)
 * - UNION_STAT_CD: R(승인 대기) → A(활성, 첫 승인 시) → D(해산)
 */
@Entity
@Table(name = "CN_UNION")
@Getter
@Setter
public class CnUnion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "union_no")
    private Long unionNo;

    @Column(name = "union_nm", length = 100, nullable = false)
    private String unionNm;

    @Column(name = "union_desc", columnDefinition = "TEXT")
    private String unionDesc;

    // 연결 그룹채팅 (첫 승인 시 생성)
    @Column(name = "grp_chat_no")
    private Long grpChatNo;

    // 연합 요청 밴드
    @Column(name = "owner_cn_no", nullable = false)
    private Long ownerCnNo;

    @Column(name = "owner_user_id", length = 20, nullable = false)
    private String ownerUserId;

    @Column(name = "union_stat_cd", length = 20, nullable = false)
    private String unionStatCd;

    @Column(name = "ins_dtime", length = 14, nullable = false)
    private String insDtime;

    @Column(name = "ins_id", length = 20, nullable = false)
    private String insId;

    @Column(name = "upd_dtime", length = 14, nullable = false)
    private String updDtime;

    @Column(name = "upd_id", length = 20, nullable = false)
    private String updId;
}
