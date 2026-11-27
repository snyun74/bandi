package com.bandi.backend.entity.clan;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/**
 * 밴드) 밴드 연합 소속 정보 (CN_UNION_GROUP)
 * - APPR_STAT_CD (BD203): RQ 요청, CN 승인, RJ 거절·내보냄, RC 요청 취소, LV 나감
 */
@Entity
@Table(name = "CN_UNION_GROUP")
@IdClass(CnUnionGroupId.class)
@Getter
@Setter
public class CnUnionGroup {

    @Id
    @Column(name = "union_no")
    private Long unionNo;

    @Id
    @Column(name = "cn_no")
    private Long cnNo;

    @Column(name = "appr_stat_cd", length = 20, nullable = false)
    private String apprStatCd;

    // 연합 승인일시
    @Column(name = "join_dtime", length = 14)
    private String joinDtime;

    @Column(name = "ins_dtime", length = 14, nullable = false)
    private String insDtime;

    @Column(name = "ins_id", length = 20, nullable = false)
    private String insId;

    @Column(name = "upd_dtime", length = 14, nullable = false)
    private String updDtime;

    @Column(name = "upd_id", length = 20, nullable = false)
    private String updId;
}
