/**
 * 밴드 연합 API 공통 타입 / 호출 헬퍼
 */

export interface UnionBandStatus {
    cnNo: number;
    cnNm: string;
    apprStatCd: 'RQ' | 'CN' | 'RJ' | 'RC' | 'LV' | string;
    owner: boolean;
}

export interface UnionSummary {
    unionNo: number;
    unionNm: string;
    unionDesc: string | null;
    unionStatCd: 'R' | 'A' | 'D' | string;
    ownerCnNo: number;
    ownerCnNm: string;
    grpChatNo: number | null;
    bands: UnionBandStatus[];
    chatMemberCnt: number;
    unionJamCnt: number;
    myBandApprStatCd: string | null;
    myCnNo: number | null;
    chatMember: boolean;
    officer: boolean;
    ownerBandOfficer: boolean;
}

export interface UnionRequestItem {
    unionNo: number;
    unionNm: string;
    unionDesc: string | null;
    unionStatCd: string;
    requestCnNo: number;
    requestCnNm: string;
    requestUserNickNm: string;
    requestDtime: string;
    apprStatCd: string;
    bands: UnionBandStatus[];
}

export interface UnionBandCandidate {
    cnNo: number;
    cnNm: string;
    memberCnt: number;
    unionApprStatCd: string | null;
}

export interface UnionMember {
    userId: string;
    userNickNm: string;
    profileUrl: string | null;
    cnNo: number | null;
    cnNm: string | null;
    chatRoleCd: string;
    officer: boolean;
    kickable: boolean;
}

export interface UnionInviteCandidate {
    userId: string;
    userNickNm: string;
    profileUrl: string | null;
    roleNm: string;
    status: 'NONE' | 'IN_CHAT' | 'IN_CHAT_OTHER';
    otherCnNm: string | null;
}

export const APPR_LABEL: Record<string, string> = {
    RQ: '대기',
    CN: '승인',
    RJ: '거절',
    RC: '취소',
    LV: '나감',
};

/** 밴드별 칩 색상 (연합 안에서 밴드 구분용, 순서 기준) */
export const BAND_CHIP_STYLES = [
    'bg-[#003C48] text-white',
    'bg-[#FFE08A] text-[#3B2A00]',
    'bg-[#B8EBCB] text-[#0B3D23]',
    'bg-[#D9D4FF] text-[#2A1F66]',
    'bg-[#FFD3C2] text-[#5A1E08]',
];

export const getUserId = () => localStorage.getItem('userId') || '';

/** JSON 요청 공통 처리 (오류 응답의 message 를 꺼내 반환) */
export const unionFetch = async <T = unknown>(
    path: string,
    options: { method?: string; body?: unknown } = {}
): Promise<{ ok: boolean; status: number; data: T | null; message: string }> => {
    try {
        const res = await fetch(path, {
            method: options.method || 'GET',
            headers: options.body !== undefined ? { 'Content-Type': 'application/json' } : undefined,
            body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
        });
        let data: unknown = null;
        if (res.status !== 204) {
            try {
                data = await res.json();
            } catch {
                data = null;
            }
        }
        const message = (data && typeof data === 'object' && 'message' in data)
            ? String((data as { message: unknown }).message)
            : '';
        return { ok: res.ok, status: res.status, data: res.ok ? (data as T) : null, message };
    } catch (e) {
        console.error('union api error', e);
        return { ok: false, status: 0, data: null, message: '서버와 통신 중 오류가 발생했습니다.' };
    }
};

/** YYYYMMDDHHMMSS → MM.DD HH:mm */
export const formatDtime = (dtime?: string | null) =>
    dtime && dtime.length >= 12 ? `${dtime.slice(4, 6)}.${dtime.slice(6, 8)} ${dtime.slice(8, 10)}:${dtime.slice(10, 12)}` : '';
