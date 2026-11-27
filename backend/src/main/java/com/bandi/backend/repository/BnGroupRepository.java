package com.bandi.backend.repository;

import com.bandi.backend.entity.band.BnGroup;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.bandi.backend.repository.projection.MyJamProjection;

public interface BnGroupRepository extends JpaRepository<BnGroup, Long> {

    @Query(value = "SELECT  G.BN_NO AS bnNo " +
            "    ,   COALESCE(MAX(U.BN_ROLE_CD), 'NORL') AS bnRoleCd " +
            "    ,   G.BN_TYPE AS bnType " +
            "    ,   G.CN_NO AS cnNo " +
            "    ,   G.BN_NM AS bnNm " +
            "    ,   G.BN_SONG_NM AS bnSongNm " +
            "    ,   G.BN_SINGER_NM AS bnSingerNm " +
            "    ,   G.BN_CONF_FG AS bnConfFg " +
            "    ,   G.BN_PASSWD_FG AS bnPasswdFg " +
            "    ,   (SELECT STRING_AGG(PNM, ', ') FROM ( " +
            "           SELECT CD.COMM_DETAIL_NM AS PNM FROM BN_SESSION S2 JOIN CM_COMM_DETAIL CD ON CD.COMM_CD = 'BD100' AND CD.COMM_DETAIL_CD = S2.BN_SESSION_TYPE_CD WHERE S2.BN_NO = G.BN_NO AND S2.BN_SESSION_JOIN_USER_ID = :userId " +
            "           UNION ALL " +
            "           SELECT CD.COMM_DETAIL_NM || '(예약)' AS PNM FROM BN_RSV_SESSION R2 JOIN CM_COMM_DETAIL CD ON CD.COMM_CD = 'BD100' AND CD.COMM_DETAIL_CD = R2.BN_SESSION_TYPE_CD WHERE R2.BN_NO = G.BN_NO AND R2.BN_SESSION_RSV_USER_ID = :userId " +
            "        ) P) AS bnPart " +
            "    ,   MAX(A.FILE_PATH) AS \"bnImg\" " +
            "FROM    BN_GROUP G " +
            "LEFT JOIN BN_USER U ON U.BN_NO = G.BN_NO AND U.BN_USER_ID = :userId AND U.BN_USER_STAT_CD = 'A' " +
            "LEFT JOIN BN_RSV_SESSION R ON R.BN_NO = G.BN_NO AND R.BN_SESSION_RSV_USER_ID = :userId " +
            "LEFT JOIN CM_ATTACHMENT A ON A.ATTACH_NO = G.ATTACH_NO " +
            "WHERE   G.BN_STAT_CD IN ('A', 'E') " +
            "    AND G.BN_CONF_FG IN ('N', 'Y', 'E') " +
            "    AND (U.BN_USER_ID IS NOT NULL OR R.BN_SESSION_RSV_USER_ID IS NOT NULL) " +
            "    AND ( " +
            "        G.BN_TYPE <> 'CLAN' OR EXISTS ( " +
            "            SELECT 1 FROM CN_GROUP CG " +
            "            JOIN CN_USER CU ON CU.CN_NO = CG.CN_NO " +
            "            WHERE CG.CN_NO = G.CN_NO " +
            "              AND CG.CN_STAT_CD = 'A' " +
            "              AND CG.CN_APPR_STAT_CD = 'CN' " +
            "              AND CU.CN_USER_ID = :userId " +
            "              AND CU.CN_USER_STAT_CD = 'A' " +
            "              AND CU.CN_USER_APPR_STAT_CD = 'CN' " +
            "        ) " +
            "    ) " +
            "    AND ( :keyword IS NULL OR :keyword = '' OR G.BN_NM LIKE CONCAT('%', :keyword, '%') OR G.BN_SONG_NM LIKE CONCAT('%', :keyword, '%') OR G.BN_SINGER_NM LIKE CONCAT('%', :keyword, '%') ) " +
            "GROUP BY G.BN_NO, G.BN_TYPE, G.CN_NO, G.BN_NM, G.BN_SONG_NM, G.BN_SINGER_NM, G.BN_CONF_FG, G.BN_PASSWD_FG, G.INS_DTIME " +
            "ORDER BY CASE G.BN_CONF_FG WHEN 'N' THEN 1 WHEN 'Y' THEN 2 WHEN 'E' THEN 3 ELSE 4 END ASC, G.INS_DTIME DESC ", 
            countQuery = "SELECT COUNT(*) FROM ( " +
            "SELECT G.BN_NO " +
            "FROM    BN_GROUP G " +
            "LEFT JOIN BN_USER U ON U.BN_NO = G.BN_NO AND U.BN_USER_ID = :userId AND U.BN_USER_STAT_CD = 'A' " +
            "LEFT JOIN BN_RSV_SESSION R ON R.BN_NO = G.BN_NO AND R.BN_SESSION_RSV_USER_ID = :userId " +
            "WHERE   G.BN_STAT_CD IN ('A', 'E') " +
            "    AND G.BN_CONF_FG IN ('N', 'Y', 'E') " +
            "    AND (U.BN_USER_ID IS NOT NULL OR R.BN_SESSION_RSV_USER_ID IS NOT NULL) " +
            "    AND ( " +
            "        G.BN_TYPE <> 'CLAN' OR EXISTS ( " +
            "            SELECT 1 FROM CN_GROUP CG " +
            "            JOIN CN_USER CU ON CU.CN_NO = CG.CN_NO " +
            "            WHERE CG.CN_NO = G.CN_NO " +
            "              AND CG.CN_STAT_CD = 'A' " +
            "              AND CG.CN_APPR_STAT_CD = 'CN' " +
            "              AND CU.CN_USER_ID = :userId " +
            "              AND CU.CN_USER_STAT_CD = 'A' " +
            "              AND CU.CN_USER_APPR_STAT_CD = 'CN' " +
            "        ) " +
            "    ) " +
            "    AND ( :keyword IS NULL OR :keyword = '' OR G.BN_NM LIKE CONCAT('%', :keyword, '%') OR G.BN_SONG_NM LIKE CONCAT('%', :keyword, '%') OR G.BN_SINGER_NM LIKE CONCAT('%', :keyword, '%') ) " +
            "GROUP BY G.BN_NO " +
            ") AS T", nativeQuery = true)
    org.springframework.data.domain.Page<MyJamProjection> findMyJams(@Param("userId") String userId, @Param("keyword") String keyword, org.springframework.data.domain.Pageable pageable);

    @Query(value = "SELECT * FROM BN_GROUP G " +
            "WHERE G.BN_STAT_CD = 'A' " +
            "AND ( (:clanId IS NULL AND G.CN_NO IS NULL) OR (:clanId IS NOT NULL AND G.CN_NO = :clanId) " +
            // 연합 합주방: 이 밴드가 승인(CN)된 진행 중(A) 연합의 합주방도 '밴드 합주팀' 목록에 함께 노출
            "      OR (:clanId IS NOT NULL AND G.UNION_NO IN ( " +
            "            SELECT UG.UNION_NO FROM CN_UNION_GROUP UG " +
            "              JOIN CN_UNION UN ON UN.UNION_NO = UG.UNION_NO " +
            "             WHERE UG.CN_NO = :clanId AND UG.APPR_STAT_CD = 'CN' AND UN.UNION_STAT_CD = 'A' )) ) " +
            "AND G.BN_CONF_FG IN ('N', 'Y') " +
            "AND ( :keyword IS NULL OR :keyword = '' " +
            "      OR REPLACE(UPPER(G.BN_NM), ' ', '') LIKE CONCAT('%', :keyword, '%') " +
            "      OR REPLACE(UPPER(G.BN_SONG_NM), ' ', '') LIKE CONCAT('%', :keyword, '%') " +
            "      OR REPLACE(UPPER(G.BN_SINGER_NM), ' ', '') LIKE CONCAT('%', :keyword, '%') ) " +
            "ORDER BY G.BN_NO DESC", nativeQuery = true)
    java.util.List<BnGroup> findFilteredBands(@Param("clanId") Long clanId, @Param("keyword") String keyword);

    java.util.List<BnGroup> findByCnNoAndBnConfFgAndBnStatCd(Long cnNo, String bnConfFg, String bnStatCd);

    /** 연합 합주방 중 진행 중(A)인 방 (연합 해산 시 종료 처리용) */
    java.util.List<BnGroup> findByUnionNoAndBnStatCd(Long unionNo, String bnStatCd);

    /** 특정 밴드가 만든 연합 합주방 중 진행 중(A)인 방 (밴드가 연합에서 나갈 때 종료 처리용) */
    java.util.List<BnGroup> findByUnionNoAndCnNoAndBnStatCd(Long unionNo, Long cnNo, String bnStatCd);
}
