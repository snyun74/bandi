package com.bandi.backend.entity.cm;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.domain.Persistable;

@Entity
@Table(name = "CM_GRP_CHAT_ROOM")
@Getter
@Setter
public class CmGrpChatRoom implements Persistable<Long> {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "grp_chat_no")
    private Long grpChatNo;

    @Column(name = "grp_chat_room_nm", length = 200, nullable = false)
    private String grpChatRoomNm;

    @Column(name = "ins_dtime", length = 14, nullable = false)
    private String insDtime;

    @Column(name = "ins_id", length = 20, nullable = false)
    private String insId;

    @Column(name = "upd_dtime", length = 14, nullable = false)
    private String updDtime;

    @Column(name = "upd_id", length = 20, nullable = false)
    private String updId;

    // 그룹채팅유형코드 (COMMON:일반, UNION:밴드연합) - NOT NULL 이므로 기본값 필수
    @Column(name = "chat_type_cd", length = 20, nullable = false)
    private String chatTypeCd = "COMMON";

    // 밴드연합고유번호 (연합 채팅방만)
    @Column(name = "union_no")
    private Long unionNo;

    // 연합요청밴드고유번호 (연합 채팅방만)
    @Column(name = "req_cn_no")
    private Long reqCnNo;

    @Transient
    private boolean isNew = true;

    @Override
    public Long getId() {
        return grpChatNo;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    @PrePersist
    @PostLoad
    void markNotNew() {
        this.isNew = false;
    }
}
