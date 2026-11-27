package com.bandi.backend.repository;

import com.bandi.backend.entity.clan.CnUnion;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CnUnionRepository extends JpaRepository<CnUnion, Long> {

    Optional<CnUnion> findByGrpChatNo(Long grpChatNo);

    /** 승인·나가기 등 상태 변경 시 동시 요청을 순서대로 처리 (SELECT ... FOR UPDATE) */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM CnUnion u WHERE u.unionNo = :unionNo")
    Optional<CnUnion> findByIdForUpdate(@Param("unionNo") Long unionNo);
}
