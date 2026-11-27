package com.bandi.backend.service;

import com.bandi.backend.dto.UnionDto;
import com.bandi.backend.entity.band.BnGroup;
import com.bandi.backend.entity.clan.CnUnion;
import com.bandi.backend.entity.clan.CnUnionGroup;
import com.bandi.backend.entity.clan.CnUnionGroupId;
import com.bandi.backend.entity.cm.CmGrpChatMessage;
import com.bandi.backend.entity.cm.CmGrpChatRoom;
import com.bandi.backend.entity.cm.CmGrpChatUser;
import com.bandi.backend.entity.cm.CmGrpChatUserId;
import com.bandi.backend.repository.*;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 밴드 연합 서비스
 *
 * 흐름: 연합 요청(R) → 상대 밴드 승인 시 연합 채팅방 생성·활성(A) → 멤버 초대 → 연합 합주방 생성
 * 권한: 요청·승인·거절·나가기·초대·내보내기는 해당 밴드의 밴드장(01)·간부(02)만, 해산·전체 취소는 요청 밴드의 밴드장·간부만
 * 상태: CN_UNION.UNION_STAT_CD R/A/D, CN_UNION_GROUP.APPR_STAT_CD RQ/CN/RJ/RC/LV
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UnionService {

    public static final String UNION_REQUESTED = "R";
    public static final String UNION_ACTIVE = "A";
    public static final String UNION_DISSOLVED = "D";

    public static final String APPR_REQUEST = "RQ";
    public static final String APPR_CONFIRM = "CN";
    public static final String APPR_REJECT = "RJ";
    public static final String APPR_CANCEL = "RC";
    public static final String APPR_LEAVE = "LV";

    public static final String CHAT_TYPE_UNION = "UNION";
    public static final String CHAT_ROLE_OWNER = "OWNER";
    public static final String CHAT_ROLE_MEMBER = "MEMBER";

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter YMDHMS = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final int NAME_MAX = 100;
    private static final int DESC_MAX = 2000;
    private static final int TARGET_MAX = 10;

    private final EntityManager em;
    private final CnUnionRepository unionRepository;
    private final CnUnionGroupRepository unionGroupRepository;
    private final CmGrpChatRoomRepository chatRoomRepository;
    private final CmGrpChatUserRepository chatUserRepository;
    private final CmGrpChatMessageRepository chatMessageRepository;
    private final ClanGroupRepository clanGroupRepository;
    private final UserRepository userRepository;
    private final PushService pushService;
    private final BnGroupRepository bnGroupRepository;
    private final BnEvaluationRepository bnEvaluationRepository;

    // =====================================================================
    // 요청 / 밴드 추가
    // =====================================================================

    /** 새 연합 요청 */
    @Transactional
    public Long createUnion(UnionDto.CreateRequest req) {
        String userId = requireUser(req.getUserId());
        Long cnNo = req.getCnNo();
        requireActiveBand(cnNo);
        requireOfficer(cnNo, userId);

        String name = req.getUnionNm() == null ? "" : req.getUnionNm().trim();
        if (name.isEmpty() || name.length() > NAME_MAX) {
            throw new IllegalArgumentException("연합 이름은 1~" + NAME_MAX + "자로 입력해 주세요.");
        }
        String desc = req.getUnionDesc() == null ? null : req.getUnionDesc().trim();
        if (desc != null && desc.isEmpty()) desc = null;
        if (desc != null && desc.length() > DESC_MAX) {
            throw new IllegalArgumentException("연합 소개는 " + DESC_MAX + "자 이내로 입력해 주세요.");
        }
        List<Long> targets = normalizeTargets(req.getTargetCnNos(), cnNo);

        String now = now();
        CnUnion union = new CnUnion();
        union.setUnionNm(name);
        union.setUnionDesc(desc);
        union.setOwnerCnNo(cnNo);
        union.setOwnerUserId(userId);
        union.setUnionStatCd(UNION_REQUESTED);
        union.setInsDtime(now);
        union.setInsId(userId);
        union.setUpdDtime(now);
        union.setUpdId(userId);
        CnUnion saved = unionRepository.save(union);

        // 요청 밴드는 승인 상태로 등록
        saveGroup(saved.getUnionNo(), cnNo, APPR_CONFIRM, now, userId, true);
        for (Long target : targets) {
            saveGroup(saved.getUnionNo(), target, APPR_REQUEST, now, userId, false);
        }

        notifyRequest(saved, targets, bandName(cnNo));
        return saved.getUnionNo();
    }

    /** 기존 연합에 밴드 추가 요청 (같은 연합에 RQ 추가) */
    @Transactional
    public void addBands(Long unionNo, UnionDto.AddBandsRequest req) {
        String userId = requireUser(req.getUserId());
        CnUnion union = lockUnion(unionNo);
        requireNotDissolved(union);
        requireConfirmedBand(unionNo, req.getCnNo());
        requireOfficer(req.getCnNo(), userId);

        List<Long> targets = normalizeTargets(req.getTargetCnNos(), req.getCnNo());
        String now = now();
        List<Long> requested = new ArrayList<>();
        for (Long target : targets) {
            Optional<CnUnionGroup> existing = unionGroupRepository.findById(new CnUnionGroupId(unionNo, target));
            if (existing.isPresent()) {
                String stat = existing.get().getApprStatCd();
                if (APPR_CONFIRM.equals(stat) || APPR_REQUEST.equals(stat)) {
                    continue; // 이미 참여 중이거나 승인 대기 중인 밴드는 건너뜀
                }
                CnUnionGroup g = existing.get();
                g.setApprStatCd(APPR_REQUEST);
                g.setJoinDtime(null);
                g.setUpdDtime(now);
                g.setUpdId(userId);
                unionGroupRepository.save(g);
            } else {
                saveGroup(unionNo, target, APPR_REQUEST, now, userId, false);
            }
            requested.add(target);
        }
        if (requested.isEmpty()) {
            throw new IllegalArgumentException("이미 참여 중이거나 승인 대기 중인 밴드입니다.");
        }
        notifyRequest(union, requested, bandName(req.getCnNo()));
    }

    // =====================================================================
    // 승인 / 거절 / 요청 취소
    // =====================================================================

    /** 연합 요청 승인: 첫 승인이면 연합 채팅방 생성, 이후에는 기존 채팅방에 참여 */
    @Transactional
    public UnionDto.Summary approve(Long unionNo, UnionDto.ActionRequest req) {
        String userId = requireUser(req.getUserId());
        CnUnion union = lockUnion(unionNo);
        requireNotDissolved(union);
        requireOfficer(req.getCnNo(), userId);
        CnUnionGroup group = requireGroupStatus(unionNo, req.getCnNo(), APPR_REQUEST, "승인할 수 있는 요청이 없습니다.");

        String now = now();
        group.setApprStatCd(APPR_CONFIRM);
        group.setJoinDtime(now);
        group.setUpdDtime(now);
        group.setUpdId(userId);
        unionGroupRepository.save(group);

        String approvingBandNm = bandName(req.getCnNo());
        if (union.getGrpChatNo() == null) {
            // 첫 승인: 연합 채팅방 생성 + 요청 밴드·승인 밴드의 밴드장·간부 참여
            CmGrpChatRoom room = new CmGrpChatRoom();
            room.setGrpChatRoomNm(union.getUnionNm());
            room.setChatTypeCd(CHAT_TYPE_UNION);
            room.setUnionNo(unionNo);
            room.setReqCnNo(union.getOwnerCnNo());
            room.setInsDtime(now);
            room.setInsId(userId);
            room.setUpdDtime(now);
            room.setUpdId(userId);
            Long grpChatNo = chatRoomRepository.save(room).getGrpChatNo();

            union.setGrpChatNo(grpChatNo);
            union.setUnionStatCd(UNION_ACTIVE);
            union.setUpdDtime(now);
            union.setUpdId(userId);
            unionRepository.save(union);

            addBandOfficers(grpChatNo, union.getOwnerCnNo(), union.getOwnerUserId(), userId, now);
            addBandOfficers(grpChatNo, req.getCnNo(), null, userId, now);
            systemMessage(grpChatNo, userId, bandName(union.getOwnerCnNo()) + " · " + approvingBandNm + " 연합 채팅방이 열렸어요", now);
        } else {
            int added = addBandOfficers(union.getGrpChatNo(), req.getCnNo(), null, userId, now);
            systemMessage(union.getGrpChatNo(), userId, approvingBandNm + "이(가) 연합에 참여했어요 · 밴드장·간부 " + added + "명 입장", now);
        }

        push(officerIds(union.getOwnerCnNo()), "밴드 연합 승인",
                approvingBandNm + "이(가) [" + union.getUnionNm() + "] 연합을 승인했어요.",
                "/main/chat/group/" + union.getGrpChatNo());
        return toSummary(union, req.getCnNo(), userId);
    }

    /** 연합 요청 거절 */
    @Transactional
    public void reject(Long unionNo, UnionDto.ActionRequest req) {
        String userId = requireUser(req.getUserId());
        CnUnion union = lockUnion(unionNo);
        requireOfficer(req.getCnNo(), userId);
        CnUnionGroup group = requireGroupStatus(unionNo, req.getCnNo(), APPR_REQUEST, "거절할 수 있는 요청이 없습니다.");

        String now = now();
        group.setApprStatCd(APPR_REJECT);
        group.setUpdDtime(now);
        group.setUpdId(userId);
        unionGroupRepository.save(group);

        closeIfNoPartner(union, userId, now);
        push(officerIds(union.getOwnerCnNo()), "밴드 연합 거절",
                bandName(req.getCnNo()) + "이(가) [" + union.getUnionNm() + "] 연합 요청을 거절했어요.", null);
    }

    /**
     * 요청 취소
     * - targetCnNo 지정: 해당 밴드에 보낸 요청만 취소 (연합에 승인된 밴드의 밴드장·간부)
     * - targetCnNo 없음: 승인 전 연합 요청 전체 취소 (요청 밴드의 밴드장·간부)
     */
    @Transactional
    public void cancel(Long unionNo, UnionDto.ActionRequest req) {
        String userId = requireUser(req.getUserId());
        CnUnion union = lockUnion(unionNo);
        requireNotDissolved(union);
        String now = now();

        if (req.getTargetCnNo() != null) {
            requireConfirmedBand(unionNo, req.getCnNo());
            requireOfficer(req.getCnNo(), userId);
            CnUnionGroup group = requireGroupStatus(unionNo, req.getTargetCnNo(), APPR_REQUEST, "취소할 수 있는 요청이 없습니다.");
            group.setApprStatCd(APPR_CANCEL);
            group.setUpdDtime(now);
            group.setUpdId(userId);
            unionGroupRepository.save(group);
            closeIfNoPartner(union, userId, now);
            return;
        }

        requireOfficer(union.getOwnerCnNo(), userId);
        if (!UNION_REQUESTED.equals(union.getUnionStatCd())) {
            throw new IllegalArgumentException("이미 연합이 시작되어 전체 취소할 수 없습니다. 해산을 이용해 주세요.");
        }
        for (CnUnionGroup g : unionGroupRepository.findByUnionNoAndApprStatCd(unionNo, APPR_REQUEST)) {
            g.setApprStatCd(APPR_CANCEL);
            g.setUpdDtime(now);
            g.setUpdId(userId);
            unionGroupRepository.save(g);
        }
        union.setUnionStatCd(UNION_DISSOLVED);
        union.setUpdDtime(now);
        union.setUpdId(userId);
        unionRepository.save(union);
    }

    // =====================================================================
    // 나가기 / 해산
    // =====================================================================

    /** 밴드의 연합 나가기 (요청 밴드는 나갈 수 없고 해산만 가능) */
    @Transactional
    public void leave(Long unionNo, UnionDto.ActionRequest req) {
        String userId = requireUser(req.getUserId());
        CnUnion union = lockUnion(unionNo);
        requireNotDissolved(union);
        requireOfficer(req.getCnNo(), userId);
        if (Objects.equals(union.getOwnerCnNo(), req.getCnNo())) {
            throw new IllegalArgumentException("연합을 요청한 밴드는 나갈 수 없습니다. 연합을 해산해 주세요.");
        }
        CnUnionGroup group = requireGroupStatus(unionNo, req.getCnNo(), APPR_CONFIRM, "연합에 참여 중인 밴드가 아닙니다.");

        String now = now();
        group.setApprStatCd(APPR_LEAVE);
        group.setUpdDtime(now);
        group.setUpdId(userId);
        unionGroupRepository.save(group);

        // 나가는 밴드가 만든 연합 합주방 종료 (해산과 같은 방식: 확정 합주는 평가 생성, 모집 중은 평가 없이)
        int endedJams = endJams(
                bnGroupRepository.findByUnionNoAndCnNoAndBnStatCd(unionNo, req.getCnNo(), "A"), userId, now);

        // 남은 승인 밴드가 요청 밴드뿐이면 연합 자동 해산 (이동 처리 불필요)
        boolean dissolving = unionGroupRepository.countByUnionNoAndApprStatCd(unionNo, APPR_CONFIRM) <= 1;

        if (union.getGrpChatNo() != null) {
            int moved = 0;
            if (!dissolving) {
                // 나가는 밴드 소속 참여자 중 연합에 남은 다른 밴드에도 가입된 사람은 그 밴드 소속으로 이동
                moved = relocateChatUsers(unionNo, union.getGrpChatNo(), req.getCnNo(), userId, now);
            }
            // 이동할 밴드가 없는 나머지 참여자는 채팅방에서 제외
            em.createNativeQuery("DELETE FROM CM_GRP_CHAT_USER WHERE GRP_CHAT_NO = :chatNo AND CN_NO = :cnNo")
                    .setParameter("chatNo", union.getGrpChatNo())
                    .setParameter("cnNo", req.getCnNo())
                    .executeUpdate();
            String text = bandName(req.getCnNo()) + "이(가) 연합에서 나갔어요";
            if (endedJams > 0) {
                text += " · 이 밴드가 만든 연합 합주방 " + endedJams + "개가 종료되었어요";
            }
            if (moved > 0) {
                text += " · 다른 참여 밴드에도 가입된 " + moved + "명은 해당 밴드 소속으로 계속 참여해요";
            }
            systemMessage(union.getGrpChatNo(), userId, text, now);
        }
        if (dissolving) {
            dissolveInternal(union, userId, now, "참여 밴드가 없어 연합이 해산되었어요");
        }
    }

    /**
     * 밴드가 연합에서 나갈 때, 그 밴드 소속 채팅 참여자를 연합에 남은 다른 승인(CN) 밴드로 이동
     * - 1순위: 밴드장·간부(01, 02)로 있는 밴드 (여러 개면 무작위)
     * - 2순위: 일반 밴드원으로 있는 밴드 (여러 개면 무작위)
     * - 해당 없으면 이동하지 않음 (이후 채팅방에서 제외)
     * @return 이동한 인원 수
     */
    @SuppressWarnings("unchecked")
    private int relocateChatUsers(Long unionNo, Long grpChatNo, Long leavingCnNo, String actor, String now) {
        List<String> userIds = em.createNativeQuery(
                        "SELECT USER_ID FROM CM_GRP_CHAT_USER WHERE GRP_CHAT_NO = :chatNo AND CN_NO = :cnNo")
                .setParameter("chatNo", grpChatNo)
                .setParameter("cnNo", leavingCnNo)
                .getResultList();
        int moved = 0;
        for (String uid : userIds) {
            // RANDOM()은 PostgreSQL 기준 (Oracle: DBMS_RANDOM.VALUE, MSSQL: NEWID(), MySQL: RAND())
            List<Object> target = em.createNativeQuery(
                            "SELECT CU.CN_NO FROM CN_USER CU " +
                            "  JOIN CN_UNION_GROUP UG ON UG.CN_NO = CU.CN_NO AND UG.UNION_NO = :unionNo AND UG.APPR_STAT_CD = 'CN' " +
                            " WHERE CU.CN_USER_ID = :userId AND CU.CN_NO <> :leavingCnNo " +
                            "   AND CU.CN_USER_STAT_CD = 'A' AND CU.CN_USER_APPR_STAT_CD = 'CN' " +
                            " ORDER BY CASE WHEN CU.CN_USER_ROLE_CD IN ('01', '02') THEN 0 ELSE 1 END, RANDOM() " +
                            " LIMIT 1")
                    .setParameter("unionNo", unionNo)
                    .setParameter("userId", uid)
                    .setParameter("leavingCnNo", leavingCnNo)
                    .getResultList();
            if (target.isEmpty()) continue;
            moved += em.createNativeQuery(
                            "UPDATE CM_GRP_CHAT_USER SET CN_NO = :toCnNo, UPD_DTIME = :now, UPD_ID = :actor " +
                            " WHERE GRP_CHAT_NO = :chatNo AND USER_ID = :userId AND CN_NO = :fromCnNo")
                    .setParameter("toCnNo", ((Number) target.get(0)).longValue())
                    .setParameter("now", now)
                    .setParameter("actor", actor)
                    .setParameter("chatNo", grpChatNo)
                    .setParameter("userId", uid)
                    .setParameter("fromCnNo", leavingCnNo)
                    .executeUpdate();
        }
        return moved;
    }

    /** 연합 해산 (요청 밴드의 밴드장·간부) - 채팅 기록은 남기고 연합 기능만 종료 */
    @Transactional
    public void dissolve(Long unionNo, UnionDto.ActionRequest req) {
        String userId = requireUser(req.getUserId());
        CnUnion union = lockUnion(unionNo);
        requireNotDissolved(union);
        requireOfficer(union.getOwnerCnNo(), userId);
        String now = now();
        for (CnUnionGroup g : unionGroupRepository.findByUnionNoAndApprStatCd(unionNo, APPR_REQUEST)) {
            g.setApprStatCd(APPR_CANCEL);
            g.setUpdDtime(now);
            g.setUpdId(userId);
            unionGroupRepository.save(g);
        }
        dissolveInternal(union, userId, now, "연합이 해산되었어요");
    }

    // =====================================================================
    // 멤버 초대 / 내보내기
    // =====================================================================

    /** 초대 후보: 초대하는 사람의 채팅방 소속 밴드 밴드원만 */
    @Transactional(readOnly = true)
    public List<UnionDto.InviteCandidate> getInviteCandidates(Long unionNo, String userId) {
        CnUnion union = requireActiveUnion(unionNo);
        CmGrpChatUser me = requireChatUser(union, userId);
        requireOfficer(me.getCnNo(), userId);

        @SuppressWarnings("unchecked")
        List<Object[]> rows = em.createNativeQuery("""
                SELECT CU.CN_USER_ID, U.USER_NICK_NM, CMA.FILE_PATH, CU.CN_USER_ROLE_CD,
                       CGU.CN_NO AS CHAT_CN_NO, CG2.CN_NM AS CHAT_CN_NM
                  FROM CN_USER CU
                  JOIN MM_USER U ON U.USER_ID = CU.CN_USER_ID
                  LEFT JOIN CM_ATTACHMENT CMA ON CMA.ATTACH_NO = U.ATTACH_NO
                  LEFT JOIN CM_GRP_CHAT_USER CGU ON CGU.GRP_CHAT_NO = :chatNo AND CGU.USER_ID = CU.CN_USER_ID
                  LEFT JOIN CN_GROUP CG2 ON CG2.CN_NO = CGU.CN_NO
                 WHERE CU.CN_NO = :cnNo
                   AND CU.CN_USER_STAT_CD = 'A' AND CU.CN_USER_APPR_STAT_CD = 'CN'
                 ORDER BY CU.CN_USER_ROLE_CD, U.USER_NICK_NM
                """)
                .setParameter("chatNo", union.getGrpChatNo())
                .setParameter("cnNo", me.getCnNo())
                .getResultList();

        List<UnionDto.InviteCandidate> result = new ArrayList<>();
        for (Object[] r : rows) {
            Long chatCnNo = r[4] == null ? null : ((Number) r[4]).longValue();
            String status = chatCnNo == null ? "NONE" : (chatCnNo.equals(me.getCnNo()) ? "IN_CHAT" : "IN_CHAT_OTHER");
            result.add(UnionDto.InviteCandidate.builder()
                    .userId((String) r[0])
                    .userNickNm((String) r[1])
                    .profileUrl((String) r[2])
                    .roleNm(roleName((String) r[3]))
                    .status(status)
                    .otherCnNm("IN_CHAT_OTHER".equals(status) ? (String) r[5] : null)
                    .build());
        }
        return result;
    }

    /** 멤버 초대: 초대하는 사람(밴드장·간부)의 소속 밴드 밴드원만 */
    @Transactional
    public int invite(Long unionNo, UnionDto.InviteRequest req) {
        String userId = requireUser(req.getUserId());
        CnUnion union = requireActiveUnion(unionNo);
        CmGrpChatUser me = requireChatUser(union, userId);
        requireOfficer(me.getCnNo(), userId);

        List<String> targets = req.getTargetUserIds() == null ? List.of()
                : req.getTargetUserIds().stream().filter(Objects::nonNull).map(String::trim)
                .filter(s -> !s.isEmpty()).distinct().collect(Collectors.toList());
        if (targets.isEmpty()) {
            throw new IllegalArgumentException("초대할 밴드원을 선택해 주세요.");
        }

        String now = now();
        List<String> invitedNames = new ArrayList<>();
        for (String target : targets) {
            if (!isBandMember(me.getCnNo(), target)) {
                throw new IllegalArgumentException("우리 밴드 밴드원만 초대할 수 있습니다.");
            }
            if (chatUserRepository.existsById(new CmGrpChatUserId(union.getGrpChatNo(), target))) {
                continue; // 이미 참여 중 (다른 밴드 소속 포함)
            }
            addChatUser(union.getGrpChatNo(), target, me.getCnNo(), CHAT_ROLE_MEMBER, userId, now);
            invitedNames.add(nickName(target));
        }
        if (!invitedNames.isEmpty()) {
            systemMessage(union.getGrpChatNo(), userId,
                    bandName(me.getCnNo()) + " " + nickName(userId) + "님이 " + String.join(", ", invitedNames) + "님을 초대했어요", now);
            push(targets, "밴드 연합 초대", "[" + union.getUnionNm() + "] 연합 채팅방에 초대되었어요.",
                    "/main/chat/group/" + union.getGrpChatNo());
        }
        return invitedNames.size();
    }

    /** 내보내기: 밴드장·간부가 자기 밴드 소속으로 초대된 일반 밴드원만 */
    @Transactional
    public void kick(Long unionNo, UnionDto.KickRequest req) {
        String userId = requireUser(req.getUserId());
        CnUnion union = requireActiveUnion(unionNo);
        CmGrpChatUser me = requireChatUser(union, userId);
        requireOfficer(me.getCnNo(), userId);

        CmGrpChatUser target = chatUserRepository.findById(new CmGrpChatUserId(union.getGrpChatNo(), req.getTargetUserId()))
                .orElseThrow(() -> new IllegalArgumentException("채팅방 참여자가 아닙니다."));
        if (!isKickable(me, target)) {
            throw new SecurityException("우리 밴드 소속의 일반 밴드원만 내보낼 수 있습니다.");
        }
        chatUserRepository.delete(target);
        systemMessage(union.getGrpChatNo(), userId, nickName(target.getUserId()) + "님이 연합 채팅방에서 나갔어요", now());
    }

    // =====================================================================
    // 조회
    // =====================================================================

    /** 밴드 상세 '밴드 연합' 영역: 밴드장·간부는 진행·대기 연합 전체, 일반 밴드원은 참여 중인 연합 채팅방만 */
    @Transactional(readOnly = true)
    public List<UnionDto.Summary> getClanUnions(Long cnNo, String userId) {
        boolean officer = isOfficer(cnNo, userId);
        @SuppressWarnings("unchecked")
        List<Number> unionNos = em.createNativeQuery("""
                SELECT DISTINCT UN.UNION_NO
                  FROM CN_UNION UN
                  JOIN CN_UNION_GROUP UG ON UG.UNION_NO = UN.UNION_NO AND UG.CN_NO = :cnNo
                 WHERE UN.UNION_STAT_CD IN ('R', 'A')
                   AND UG.APPR_STAT_CD IN ('RQ', 'CN')
                   AND ( :officer = TRUE
                         OR (UG.APPR_STAT_CD = 'CN' AND EXISTS (
                               SELECT 1 FROM CM_GRP_CHAT_USER CGU
                                WHERE CGU.GRP_CHAT_NO = UN.GRP_CHAT_NO AND CGU.USER_ID = :userId)) )
                 ORDER BY UN.UNION_NO DESC
                """)
                .setParameter("cnNo", cnNo)
                .setParameter("officer", officer)
                .setParameter("userId", userId == null ? "" : userId)
                .getResultList();

        List<UnionDto.Summary> result = new ArrayList<>();
        for (Number no : unionNos) {
            unionRepository.findById(no.longValue()).ifPresent(u -> result.add(toSummary(u, cnNo, userId)));
        }
        return result;
    }

    /** 연합 채팅방 기준 연합 정보 (그룹 채팅방에서 연합 기능 표시용, 연합 채팅방이 아니면 null) */
    @Transactional(readOnly = true)
    public UnionDto.Summary getByChat(Long grpChatNo, String userId) {
        return unionRepository.findByGrpChatNo(grpChatNo).map(u -> {
            Long myCnNo = chatUserRepository.findById(new CmGrpChatUserId(grpChatNo, userId == null ? "" : userId))
                    .map(CmGrpChatUser::getCnNo).orElse(null);
            return toSummary(u, myCnNo, userId);
        }).orElse(null);
    }

    /** 받은 요청(RQ) + 최근 처리 내역 / 보낸 요청 (밴드장·간부) */
    @Transactional(readOnly = true)
    public Map<String, List<UnionDto.RequestItem>> getRequests(Long cnNo, String userId) {
        requireOfficer(cnNo, userId);

        @SuppressWarnings("unchecked")
        List<Object[]> received = em.createNativeQuery("""
                SELECT UG.UNION_NO, UG.APPR_STAT_CD, UG.INS_ID, UG.INS_DTIME
                  FROM CN_UNION_GROUP UG
                  JOIN CN_UNION UN ON UN.UNION_NO = UG.UNION_NO
                 WHERE UG.CN_NO = :cnNo
                   AND UN.OWNER_CN_NO <> :cnNo
                   AND UN.UNION_STAT_CD <> 'D'
                   AND ( UG.APPR_STAT_CD = 'RQ' OR UG.APPR_STAT_CD IN ('CN', 'RJ') )
                 ORDER BY CASE WHEN UG.APPR_STAT_CD = 'RQ' THEN 0 ELSE 1 END, UG.UPD_DTIME DESC
                 LIMIT 30
                """)
                .setParameter("cnNo", cnNo)
                .getResultList();

        List<UnionDto.RequestItem> receivedItems = new ArrayList<>();
        for (Object[] r : received) {
            CnUnion u = unionRepository.findById(((Number) r[0]).longValue()).orElse(null);
            if (u == null) continue;
            String requesterId = (String) r[2];
            Long requestCnNo = requesterBand(u, requesterId);
            receivedItems.add(UnionDto.RequestItem.builder()
                    .unionNo(u.getUnionNo())
                    .unionNm(u.getUnionNm())
                    .unionDesc(u.getUnionDesc())
                    .unionStatCd(u.getUnionStatCd())
                    .requestCnNo(requestCnNo)
                    .requestCnNm(bandName(requestCnNo))
                    .requestUserNickNm(nickName(requesterId))
                    .requestDtime((String) r[3])
                    .apprStatCd((String) r[1])
                    .bands(bandStatuses(u))
                    .build());
        }

        @SuppressWarnings("unchecked")
        List<Number> sentNos = em.createNativeQuery("""
                SELECT UN.UNION_NO FROM CN_UNION UN
                 WHERE UN.OWNER_CN_NO = :cnNo AND UN.UNION_STAT_CD IN ('R', 'A')
                 ORDER BY UN.UNION_NO DESC LIMIT 30
                """)
                .setParameter("cnNo", cnNo)
                .getResultList();
        List<UnionDto.RequestItem> sentItems = new ArrayList<>();
        for (Number no : sentNos) {
            unionRepository.findById(no.longValue()).ifPresent(u -> sentItems.add(UnionDto.RequestItem.builder()
                    .unionNo(u.getUnionNo())
                    .unionNm(u.getUnionNm())
                    .unionDesc(u.getUnionDesc())
                    .unionStatCd(u.getUnionStatCd())
                    .requestCnNo(u.getOwnerCnNo())
                    .requestCnNm(bandName(u.getOwnerCnNo()))
                    .requestUserNickNm(nickName(u.getOwnerUserId()))
                    .requestDtime(u.getInsDtime())
                    .apprStatCd(APPR_CONFIRM)
                    .bands(bandStatuses(u))
                    .build()));
        }

        Map<String, List<UnionDto.RequestItem>> result = new LinkedHashMap<>();
        result.put("received", receivedItems);
        result.put("sent", sentItems);
        return result;
    }

    /** 연합 요청 대상 밴드 검색 (승인된 활성 밴드, 본인 밴드 제외) */
    @Transactional(readOnly = true)
    public List<UnionDto.BandCandidate> searchBands(String keyword, Long excludeCnNo, Long unionNo) {
        String kw = keyword == null ? "" : keyword.trim().toLowerCase();
        @SuppressWarnings("unchecked")
        List<Object[]> rows = em.createNativeQuery("""
                SELECT CG.CN_NO, CG.CN_NM,
                       (SELECT COUNT(1) FROM CN_USER CU WHERE CU.CN_NO = CG.CN_NO
                           AND CU.CN_USER_STAT_CD = 'A' AND CU.CN_USER_APPR_STAT_CD = 'CN') AS MEMBER_CNT,
                       (SELECT UG.APPR_STAT_CD FROM CN_UNION_GROUP UG
                         WHERE UG.UNION_NO = :unionNo AND UG.CN_NO = CG.CN_NO) AS UNION_STAT
                  FROM CN_GROUP CG
                 WHERE CG.CN_STAT_CD = 'A' AND CG.CN_APPR_STAT_CD = 'CN'
                   AND CG.CN_NO <> :excludeCnNo
                   AND ( :kw = '' OR LOWER(CG.CN_NM) LIKE :pattern ESCAPE '!' )
                 ORDER BY CG.CN_NM
                 LIMIT 30
                """)
                .setParameter("unionNo", unionNo == null ? -1L : unionNo)
                .setParameter("excludeCnNo", excludeCnNo == null ? -1L : excludeCnNo)
                .setParameter("kw", kw)
                .setParameter("pattern", "%" + kw.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%")
                .getResultList();
        return rows.stream().map(r -> UnionDto.BandCandidate.builder()
                .cnNo(((Number) r[0]).longValue())
                .cnNm((String) r[1])
                .memberCnt(((Number) r[2]).longValue())
                .unionApprStatCd((String) r[3])
                .build()).collect(Collectors.toList());
    }

    /** 연합 채팅방 참여자 (참여자만 조회 가능) */
    @Transactional(readOnly = true)
    public List<UnionDto.Member> getMembers(Long unionNo, String userId) {
        CnUnion union = unionRepository.findById(unionNo)
                .orElseThrow(() -> new IllegalArgumentException("연합을 찾을 수 없습니다."));
        if (union.getGrpChatNo() == null) return List.of();
        CmGrpChatUser me = requireChatUser(union, userId);
        boolean canKick = UNION_ACTIVE.equals(union.getUnionStatCd()) && isOfficer(me.getCnNo(), userId);

        List<CmGrpChatUser> chatUsers = em.createQuery(
                        "SELECT c FROM CmGrpChatUser c WHERE c.grpChatNo = :chatNo", CmGrpChatUser.class)
                .setParameter("chatNo", union.getGrpChatNo())
                .getResultList();
        List<UnionDto.Member> result = new ArrayList<>();
        for (CmGrpChatUser cu : chatUsers) {
            boolean officer = isOfficer(cu.getCnNo(), cu.getUserId());
            Object[] profile = userProfile(cu.getUserId());
            result.add(UnionDto.Member.builder()
                    .userId(cu.getUserId())
                    .userNickNm((String) profile[0])
                    .profileUrl((String) profile[1])
                    .cnNo(cu.getCnNo())
                    .cnNm(bandName(cu.getCnNo()))
                    .chatRoleCd(cu.getChatRoleCd())
                    .officer(officer)
                    .kickable(canKick && isKickable(me, cu))
                    .build());
        }
        result.sort(Comparator.comparing((UnionDto.Member m) -> m.getCnNm() == null ? "" : m.getCnNm())
                .thenComparing(m -> !m.isOfficer())
                .thenComparing(m -> m.getUserNickNm() == null ? "" : m.getUserNickNm()));
        return result;
    }

    // =====================================================================
    // 연합 합주방 (BandService 에서 사용)
    // =====================================================================

    /** 연합 합주방 생성 가능 여부 확인 후 생성자의 채팅방 소속 밴드 반환 */
    @Transactional(readOnly = true)
    public CnUnion requireJamCreatable(Long unionNo, String userId) {
        CnUnion union = requireActiveUnion(unionNo);
        // 연합 합주방은 채팅 소속 밴드의 밴드장·간부만 만들 수 있음 (일반 밴드원은 채팅·참여만)
        CmGrpChatUser me = requireChatUser(union, userId);
        requireOfficer(me.getCnNo(), userId);
        return union;
    }

    /** 연합 채팅방 참여자의 소속 밴드 */
    @Transactional(readOnly = true)
    public Long chatCnNo(CnUnion union, String userId) {
        return requireChatUser(union, userId).getCnNo();
    }

    /** 연합 합주방 참여·대기 예약 시: 연합 채팅방 참여자만 허용 */
    @Transactional(readOnly = true)
    public void requireUnionJamParticipant(Long unionNo, String userId) {
        CnUnion union = unionRepository.findById(unionNo)
                .orElseThrow(() -> new IllegalArgumentException("연합을 찾을 수 없습니다."));
        if (union.getGrpChatNo() == null
                || userId == null
                || !chatUserRepository.existsById(new CmGrpChatUserId(union.getGrpChatNo(), userId))) {
            throw new IllegalArgumentException("연합 채팅방 참여자만 참여할 수 있는 합주방입니다.");
        }
    }

    /** 연합 합주방 생성 알림 */
    @Transactional
    public void announceJamCreated(CnUnion union, String userId, String jamTitle) {
        if (union.getGrpChatNo() != null) {
            systemMessage(union.getGrpChatNo(), userId, "'" + jamTitle + "' 연합 합주방이 만들어졌어요", now());
        }
    }

    // =====================================================================
    // 내부 공통
    // =====================================================================

    private UnionDto.Summary toSummary(CnUnion u, Long viewCnNo, String userId) {
        String uid = userId == null ? "" : userId;
        boolean chatMember = u.getGrpChatNo() != null
                && chatUserRepository.existsById(new CmGrpChatUserId(u.getGrpChatNo(), uid));
        String myStat = viewCnNo == null ? null
                : unionGroupRepository.findById(new CnUnionGroupId(u.getUnionNo(), viewCnNo))
                .map(CnUnionGroup::getApprStatCd).orElse(null);
        long chatCnt = u.getGrpChatNo() == null ? 0
                : ((Number) em.createNativeQuery("SELECT COUNT(1) FROM CM_GRP_CHAT_USER WHERE GRP_CHAT_NO = :n")
                .setParameter("n", u.getGrpChatNo()).getSingleResult()).longValue();
        long jamCnt = ((Number) em.createNativeQuery(
                        "SELECT COUNT(1) FROM BN_GROUP WHERE UNION_NO = :n AND BN_STAT_CD = 'A'")
                .setParameter("n", u.getUnionNo()).getSingleResult()).longValue();

        return UnionDto.Summary.builder()
                .unionNo(u.getUnionNo())
                .unionNm(u.getUnionNm())
                .unionDesc(u.getUnionDesc())
                .unionStatCd(u.getUnionStatCd())
                .ownerCnNo(u.getOwnerCnNo())
                .ownerCnNm(bandName(u.getOwnerCnNo()))
                .grpChatNo(u.getGrpChatNo())
                .bands(bandStatuses(u))
                .chatMemberCnt(chatCnt)
                .unionJamCnt(jamCnt)
                .myBandApprStatCd(myStat)
                .myCnNo(viewCnNo)
                .chatMember(chatMember)
                .officer(viewCnNo != null && isOfficer(viewCnNo, uid))
                .ownerBandOfficer(isOfficer(u.getOwnerCnNo(), uid))
                .build();
    }

    /** 승인(CN) + 대기(RQ) 밴드 목록 (요청 밴드 먼저) */
    private List<UnionDto.BandStatus> bandStatuses(CnUnion u) {
        return unionGroupRepository.findByUnionNo(u.getUnionNo()).stream()
                .filter(g -> APPR_CONFIRM.equals(g.getApprStatCd()) || APPR_REQUEST.equals(g.getApprStatCd()))
                .sorted(Comparator.comparing((CnUnionGroup g) -> !g.getCnNo().equals(u.getOwnerCnNo()))
                        .thenComparing(g -> APPR_REQUEST.equals(g.getApprStatCd()))
                        .thenComparing(CnUnionGroup::getInsDtime))
                .map(g -> UnionDto.BandStatus.builder()
                        .cnNo(g.getCnNo())
                        .cnNm(bandName(g.getCnNo()))
                        .apprStatCd(g.getApprStatCd())
                        .owner(g.getCnNo().equals(u.getOwnerCnNo()))
                        .build())
                .collect(Collectors.toList());
    }

    /** 요청자가 밴드장·간부인 연합 참여 밴드 (요청 밴드 우선) */
    private Long requesterBand(CnUnion u, String requesterId) {
        if (isOfficer(u.getOwnerCnNo(), requesterId)) return u.getOwnerCnNo();
        return unionGroupRepository.findByUnionNoAndApprStatCd(u.getUnionNo(), APPR_CONFIRM).stream()
                .map(CnUnionGroup::getCnNo)
                .filter(cn -> isOfficer(cn, requesterId))
                .findFirst().orElse(u.getOwnerCnNo());
    }

    private void dissolveInternal(CnUnion union, String userId, String now, String message) {
        union.setUnionStatCd(UNION_DISSOLVED);
        union.setUpdDtime(now);
        union.setUpdId(userId);
        unionRepository.save(union);

        int ended = endUnionJams(union.getUnionNo(), userId, now);
        if (union.getGrpChatNo() != null) {
            systemMessage(union.getGrpChatNo(), userId,
                    ended > 0 ? message + " · 연합 합주방 " + ended + "개가 종료되었어요" : message, now);
        }
    }

    /**
     * 연합 해산 시 진행 중인 연합 합주방 종료 (기존 합주 종료와 동일하게 BN_CONF_FG·BN_STAT_CD = 'E')
     * - 확정(Y)된 합주: 기존 종료와 같이 멤버 평가 대상 생성
     * - 모집 중(N) 합주: 팀이 완성되지 않았으므로 평가 없이 종료
     */
    private int endUnionJams(Long unionNo, String userId, String now) {
        return endJams(bnGroupRepository.findByUnionNoAndBnStatCd(unionNo, "A"), userId, now);
    }

    /** 합주방 종료 공통 (해산: 연합 전체 / 나가기: 나간 밴드가 만든 방) */
    private int endJams(List<BnGroup> jams, String userId, String now) {
        for (BnGroup jam : jams) {
            if ("Y".equals(jam.getBnConfFg())) {
                bnEvaluationRepository.insertEvaluationsFromSession(jam.getBnNo(), now, userId);
            }
            jam.setBnConfFg("E");
            jam.setBnStatCd("E");
            jam.setUpdDtime(now);
            jam.setUpdId(userId);
            bnGroupRepository.save(jam);
        }
        return jams.size();
    }

    /** 해산된 연합 채팅방인지 (메시지 전송 차단용) */
    @Transactional(readOnly = true)
    public boolean isDissolvedUnionChat(Long grpChatNo) {
        return unionRepository.findByGrpChatNo(grpChatNo)
                .map(u -> UNION_DISSOLVED.equals(u.getUnionStatCd()))
                .orElse(false);
    }

    /** 승인 전 연합에서 대기 중인 밴드가 모두 사라지면 연합 종료 */
    private void closeIfNoPartner(CnUnion union, String userId, String now) {
        if (UNION_REQUESTED.equals(union.getUnionStatCd())
                && unionGroupRepository.countByUnionNoAndApprStatCd(union.getUnionNo(), APPR_REQUEST) == 0) {
            union.setUnionStatCd(UNION_DISSOLVED);
            union.setUpdDtime(now);
            union.setUpdId(userId);
            unionRepository.save(union);
        }
    }

    /** 밴드의 밴드장·간부를 채팅방에 추가 (이미 참여 중이면 건너뜀), 추가 인원 반환 */
    private int addBandOfficers(Long grpChatNo, Long cnNo, String ownerUserId, String actor, String now) {
        int added = 0;
        for (String officerId : officerIds(cnNo)) {
            if (chatUserRepository.existsById(new CmGrpChatUserId(grpChatNo, officerId))) continue;
            String role = officerId.equals(ownerUserId) ? CHAT_ROLE_OWNER : CHAT_ROLE_MEMBER;
            addChatUser(grpChatNo, officerId, cnNo, role, actor, now);
            added++;
        }
        // 요청자가 밴드장·간부 목록에서 빠진 경우(권한 변경 등)에도 방장은 참여
        if (ownerUserId != null && !chatUserRepository.existsById(new CmGrpChatUserId(grpChatNo, ownerUserId))
                && isBandMember(cnNo, ownerUserId)) {
            addChatUser(grpChatNo, ownerUserId, cnNo, CHAT_ROLE_OWNER, actor, now);
            added++;
        }
        return added;
    }

    private void addChatUser(Long grpChatNo, String userId, Long cnNo, String role, String actor, String now) {
        CmGrpChatUser cu = new CmGrpChatUser();
        cu.setGrpChatNo(grpChatNo);
        cu.setUserId(userId);
        cu.setCnNo(cnNo);
        cu.setChatRoleCd(role);
        cu.setInsDtime(now);
        cu.setInsId(actor);
        cu.setUpdDtime(now);
        cu.setUpdId(actor);
        chatUserRepository.save(cu);
    }

    /** 일반 밴드원(밴드장·간부 아님)이고 같은 밴드 소속, 본인 아님 */
    private boolean isKickable(CmGrpChatUser me, CmGrpChatUser target) {
        return !target.getUserId().equals(me.getUserId())
                && Objects.equals(target.getCnNo(), me.getCnNo())
                && !CHAT_ROLE_OWNER.equals(target.getChatRoleCd())
                && !isOfficer(target.getCnNo(), target.getUserId());
    }

    /** 시스템 메시지 (채팅 화면에서 가운데 안내 문구로 표시) */
    private void systemMessage(Long grpChatNo, String actorId, String text, String now) {
        CmGrpChatMessage msg = new CmGrpChatMessage();
        msg.setGrpChatNo(grpChatNo);
        msg.setGrpChatSndUserId(actorId);
        msg.setGrpChatMsgTypeCd("SYSTEM");
        msg.setGrpChatMsg(text);
        msg.setGrpChatSndDtime(now);
        msg.setGrpChatStatCd("A");
        msg.setInsDtime(now);
        msg.setUpdDtime(now);
        chatMessageRepository.save(msg);
    }

    private void saveGroup(Long unionNo, Long cnNo, String stat, String now, String userId, boolean joined) {
        CnUnionGroup g = new CnUnionGroup();
        g.setUnionNo(unionNo);
        g.setCnNo(cnNo);
        g.setApprStatCd(stat);
        g.setJoinDtime(joined ? now : null);
        g.setInsDtime(now);
        g.setInsId(userId);
        g.setUpdDtime(now);
        g.setUpdId(userId);
        unionGroupRepository.save(g);
    }

    private List<Long> normalizeTargets(List<Long> targets, Long selfCnNo) {
        List<Long> list = targets == null ? List.of() : targets.stream()
                .filter(Objects::nonNull)
                .filter(t -> !t.equals(selfCnNo))
                .distinct()
                .collect(Collectors.toList());
        if (list.isEmpty()) {
            throw new IllegalArgumentException("함께할 밴드를 선택해 주세요.");
        }
        if (list.size() > TARGET_MAX) {
            throw new IllegalArgumentException("한 번에 최대 " + TARGET_MAX + "개 밴드까지 요청할 수 있습니다.");
        }
        for (Long t : list) {
            if (!isActiveBand(t)) {
                throw new IllegalArgumentException("요청할 수 없는 밴드가 포함되어 있습니다.");
            }
        }
        return list;
    }

    private void notifyRequest(CnUnion union, List<Long> targets, String requestBandNm) {
        for (Long target : targets) {
            push(officerIds(target), "밴드 연합 요청",
                    requestBandNm + "에서 [" + union.getUnionNm() + "] 연합을 요청했어요.",
                    "/main/clan/" + target + "/union/requests");
        }
    }

    private void push(List<String> userIds, String title, String body, String link) {
        for (String id : userIds) {
            try {
                pushService.sendPush(id, title, body, link, "UN", "UN_" + id);
            } catch (Exception e) {
                log.warn("연합 푸시 발송 실패 user={}: {}", id, e.getMessage());
            }
        }
    }

    private CnUnion lockUnion(Long unionNo) {
        return unionRepository.findByIdForUpdate(unionNo)
                .orElseThrow(() -> new IllegalArgumentException("연합을 찾을 수 없습니다."));
    }

    private CnUnion requireActiveUnion(Long unionNo) {
        CnUnion u = unionRepository.findById(unionNo)
                .orElseThrow(() -> new IllegalArgumentException("연합을 찾을 수 없습니다."));
        if (!UNION_ACTIVE.equals(u.getUnionStatCd()) || u.getGrpChatNo() == null) {
            throw new IllegalArgumentException("진행 중인 연합이 아닙니다.");
        }
        return u;
    }

    private void requireNotDissolved(CnUnion u) {
        if (UNION_DISSOLVED.equals(u.getUnionStatCd())) {
            throw new IllegalArgumentException("해산된 연합입니다.");
        }
    }

    private CmGrpChatUser requireChatUser(CnUnion union, String userId) {
        if (union.getGrpChatNo() == null || userId == null) {
            throw new SecurityException("연합 채팅방 참여자만 이용할 수 있습니다.");
        }
        return chatUserRepository.findById(new CmGrpChatUserId(union.getGrpChatNo(), userId))
                .orElseThrow(() -> new SecurityException("연합 채팅방 참여자만 이용할 수 있습니다."));
    }

    private CnUnionGroup requireGroupStatus(Long unionNo, Long cnNo, String stat, String message) {
        return unionGroupRepository.findById(new CnUnionGroupId(unionNo, cnNo))
                .filter(g -> stat.equals(g.getApprStatCd()))
                .orElseThrow(() -> new IllegalArgumentException(message));
    }

    private void requireConfirmedBand(Long unionNo, Long cnNo) {
        if (cnNo == null) {
            throw new IllegalArgumentException("밴드 정보가 없습니다.");
        }
        requireGroupStatus(unionNo, cnNo, APPR_CONFIRM, "연합에 참여 중인 밴드만 요청할 수 있습니다.");
    }

    private String requireUser(String userId) {
        if (userId == null || userId.isBlank() || !userRepository.existsById(userId.trim())) {
            throw new SecurityException("로그인이 필요한 서비스입니다.");
        }
        return userId.trim();
    }

    private void requireOfficer(Long cnNo, String userId) {
        if (!isOfficer(cnNo, userId)) {
            throw new SecurityException("밴드장 또는 간부만 할 수 있습니다.");
        }
    }

    private void requireActiveBand(Long cnNo) {
        if (!isActiveBand(cnNo)) {
            throw new IllegalArgumentException("밴드를 찾을 수 없습니다.");
        }
    }

    private boolean isOfficer(Long cnNo, String userId) {
        if (cnNo == null || userId == null || userId.isBlank()) return false;
        return count("SELECT COUNT(1) FROM CN_USER WHERE CN_NO = :cnNo AND CN_USER_ID = :userId " +
                "AND CN_USER_ROLE_CD IN ('01', '02') AND CN_USER_STAT_CD = 'A' AND CN_USER_APPR_STAT_CD = 'CN'", cnNo, userId) > 0;
    }

    private boolean isBandMember(Long cnNo, String userId) {
        if (cnNo == null || userId == null) return false;
        return count("SELECT COUNT(1) FROM CN_USER WHERE CN_NO = :cnNo AND CN_USER_ID = :userId " +
                "AND CN_USER_STAT_CD = 'A' AND CN_USER_APPR_STAT_CD = 'CN'", cnNo, userId) > 0;
    }

    private boolean isActiveBand(Long cnNo) {
        if (cnNo == null) return false;
        return ((Number) em.createNativeQuery(
                        "SELECT COUNT(1) FROM CN_GROUP WHERE CN_NO = :cnNo AND CN_STAT_CD = 'A' AND CN_APPR_STAT_CD = 'CN'")
                .setParameter("cnNo", cnNo).getSingleResult()).longValue() > 0;
    }

    private long count(String sql, Long cnNo, String userId) {
        return ((Number) em.createNativeQuery(sql)
                .setParameter("cnNo", cnNo)
                .setParameter("userId", userId)
                .getSingleResult()).longValue();
    }

    @SuppressWarnings("unchecked")
    private List<String> officerIds(Long cnNo) {
        if (cnNo == null) return List.of();
        return em.createNativeQuery("SELECT CN_USER_ID FROM CN_USER WHERE CN_NO = :cnNo " +
                        "AND CN_USER_ROLE_CD IN ('01', '02') AND CN_USER_STAT_CD = 'A' AND CN_USER_APPR_STAT_CD = 'CN' " +
                        "ORDER BY CN_USER_ROLE_CD")
                .setParameter("cnNo", cnNo)
                .getResultList();
    }

    private String bandName(Long cnNo) {
        if (cnNo == null) return null;
        return clanGroupRepository.findById(cnNo).map(c -> c.getCnNm()).orElse("밴드");
    }

    private String nickName(String userId) {
        return (String) userProfile(userId)[0];
    }

    private Object[] userProfile(String userId) {
        try {
            Object r = em.createNativeQuery("SELECT U.USER_NICK_NM, CMA.FILE_PATH FROM MM_USER U " +
                            "LEFT JOIN CM_ATTACHMENT CMA ON CMA.ATTACH_NO = U.ATTACH_NO WHERE U.USER_ID = :userId")
                    .setParameter("userId", userId)
                    .getSingleResult();
            Object[] row = (Object[]) r;
            return new Object[]{row[0] != null ? row[0] : "사용자", row[1]};
        } catch (Exception e) {
            return new Object[]{"사용자", null};
        }
    }

    private String roleName(String roleCd) {
        if ("01".equals(roleCd)) return "밴드장";
        if ("02".equals(roleCd)) return "간부";
        return "멤버";
    }

    private String now() {
        return LocalDateTime.now(KST).format(YMDHMS);
    }
}
