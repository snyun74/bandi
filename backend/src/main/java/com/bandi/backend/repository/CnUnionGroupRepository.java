package com.bandi.backend.repository;

import com.bandi.backend.entity.clan.CnUnionGroup;
import com.bandi.backend.entity.clan.CnUnionGroupId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CnUnionGroupRepository extends JpaRepository<CnUnionGroup, CnUnionGroupId> {

    List<CnUnionGroup> findByUnionNo(Long unionNo);

    List<CnUnionGroup> findByUnionNoAndApprStatCd(Long unionNo, String apprStatCd);

    long countByUnionNoAndApprStatCd(Long unionNo, String apprStatCd);
}
