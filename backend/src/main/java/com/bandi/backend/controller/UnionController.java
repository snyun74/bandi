package com.bandi.backend.controller;

import com.bandi.backend.dto.UnionDto;
import com.bandi.backend.service.UnionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.function.Supplier;

/**
 * 밴드 연합 API
 */
@Slf4j
@RestController
@RequestMapping("/api/unions")
@RequiredArgsConstructor
public class UnionController {

    private final UnionService unionService;

    /** 밴드 상세 '밴드 연합' 영역 목록 */
    @GetMapping("/clan/{cnNo}")
    public ResponseEntity<?> getClanUnions(@PathVariable Long cnNo, @RequestParam(required = false) String userId) {
        return handle(() -> ResponseEntity.ok(unionService.getClanUnions(cnNo, userId)));
    }

    /** 받은 / 보낸 연합 요청 (밴드장·간부) */
    @GetMapping("/clan/{cnNo}/requests")
    public ResponseEntity<?> getRequests(@PathVariable Long cnNo, @RequestParam String userId) {
        return handle(() -> ResponseEntity.ok(unionService.getRequests(cnNo, userId)));
    }

    /** 연합 요청 대상 밴드 검색 */
    @GetMapping("/bands/search")
    public ResponseEntity<?> searchBands(@RequestParam(required = false) String keyword,
                                         @RequestParam Long cnNo,
                                         @RequestParam(required = false) Long unionNo) {
        return handle(() -> ResponseEntity.ok(unionService.searchBands(keyword, cnNo, unionNo)));
    }

    /** 연합 채팅방 기준 연합 정보 (연합 채팅방이 아니면 204) */
    @GetMapping("/by-chat/{grpChatNo}")
    public ResponseEntity<?> getByChat(@PathVariable Long grpChatNo, @RequestParam(required = false) String userId) {
        return handle(() -> {
            UnionDto.Summary summary = unionService.getByChat(grpChatNo, userId);
            return summary == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(summary);
        });
    }

    /** 새 연합 요청 */
    @PostMapping
    public ResponseEntity<?> create(@RequestBody UnionDto.CreateRequest req) {
        return handle(() -> ResponseEntity.ok(Map.of("unionNo", unionService.createUnion(req))));
    }

    /** 기존 연합에 밴드 추가 요청 */
    @PostMapping("/{unionNo}/bands")
    public ResponseEntity<?> addBands(@PathVariable Long unionNo, @RequestBody UnionDto.AddBandsRequest req) {
        return handle(() -> {
            unionService.addBands(unionNo, req);
            return ResponseEntity.ok(Map.of("message", "요청을 보냈습니다."));
        });
    }

    @PostMapping("/{unionNo}/approve")
    public ResponseEntity<?> approve(@PathVariable Long unionNo, @RequestBody UnionDto.ActionRequest req) {
        return handle(() -> ResponseEntity.ok(unionService.approve(unionNo, req)));
    }

    @PostMapping("/{unionNo}/reject")
    public ResponseEntity<?> reject(@PathVariable Long unionNo, @RequestBody UnionDto.ActionRequest req) {
        return handle(() -> {
            unionService.reject(unionNo, req);
            return ResponseEntity.ok(Map.of("message", "거절했습니다."));
        });
    }

    @PostMapping("/{unionNo}/cancel")
    public ResponseEntity<?> cancel(@PathVariable Long unionNo, @RequestBody UnionDto.ActionRequest req) {
        return handle(() -> {
            unionService.cancel(unionNo, req);
            return ResponseEntity.ok(Map.of("message", "요청을 취소했습니다."));
        });
    }

    @PostMapping("/{unionNo}/leave")
    public ResponseEntity<?> leave(@PathVariable Long unionNo, @RequestBody UnionDto.ActionRequest req) {
        return handle(() -> {
            unionService.leave(unionNo, req);
            return ResponseEntity.ok(Map.of("message", "연합에서 나갔습니다."));
        });
    }

    @PostMapping("/{unionNo}/dissolve")
    public ResponseEntity<?> dissolve(@PathVariable Long unionNo, @RequestBody UnionDto.ActionRequest req) {
        return handle(() -> {
            unionService.dissolve(unionNo, req);
            return ResponseEntity.ok(Map.of("message", "연합을 해산했습니다."));
        });
    }

    /** 연합 채팅방 참여자 */
    @GetMapping("/{unionNo}/members")
    public ResponseEntity<?> getMembers(@PathVariable Long unionNo, @RequestParam String userId) {
        return handle(() -> ResponseEntity.ok(unionService.getMembers(unionNo, userId)));
    }

    /** 초대 후보 (초대하는 사람의 소속 밴드 밴드원) */
    @GetMapping("/{unionNo}/invite-candidates")
    public ResponseEntity<?> getInviteCandidates(@PathVariable Long unionNo, @RequestParam String userId) {
        return handle(() -> ResponseEntity.ok(unionService.getInviteCandidates(unionNo, userId)));
    }

    @PostMapping("/{unionNo}/invite")
    public ResponseEntity<?> invite(@PathVariable Long unionNo, @RequestBody UnionDto.InviteRequest req) {
        return handle(() -> ResponseEntity.ok(Map.of("invited", unionService.invite(unionNo, req))));
    }

    @PostMapping("/{unionNo}/kick")
    public ResponseEntity<?> kick(@PathVariable Long unionNo, @RequestBody UnionDto.KickRequest req) {
        return handle(() -> {
            unionService.kick(unionNo, req);
            return ResponseEntity.ok(Map.of("message", "내보냈습니다."));
        });
    }

    /** 입력 오류 400, 권한 403, 그 외 500 (내부 오류 내용은 노출하지 않음) */
    private ResponseEntity<?> handle(Supplier<ResponseEntity<?>> action) {
        try {
            return action.get();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("message", e.getMessage()));
        } catch (Exception e) {
            log.error("밴드 연합 처리 중 오류", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("message", "밴드 연합 처리 중 오류가 발생했습니다."));
        }
    }
}
