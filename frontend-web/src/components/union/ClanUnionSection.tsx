import React, { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { FaPlus, FaComments, FaChevronRight } from 'react-icons/fa';
import CommonModal from '../common/CommonModal';
import { getUserId, unionFetch } from '../../utils/unionApi';
import type { UnionRequestItem, UnionSummary } from '../../utils/unionApi';

interface ClanUnionSectionProps {
    clanId: string | number;
    /** 내 밴드 역할 (01 밴드장, 02 간부, 그 외) */
    myRole: string | null;
}

/**
 * 밴드 상세 - '밴드 연합' 영역
 * - 밴드장·간부: 연합 요청, 받은 요청 알림, 진행·대기 연합 전체
 * - 일반 밴드원: 초대받은 연합 채팅방만 (없으면 영역을 숨김)
 */
const ClanUnionSection: React.FC<ClanUnionSectionProps> = ({ clanId, myRole }) => {
    const navigate = useNavigate();
    const userId = getUserId();
    const isOfficer = myRole === '01' || myRole === '02';

    const [unions, setUnions] = useState<UnionSummary[]>([]);
    const [pendingReceived, setPendingReceived] = useState(0);
    const [loaded, setLoaded] = useState(false);
    const [confirm, setConfirm] = useState<{ message: string; onConfirm: () => void } | null>(null);
    const [alertMessage, setAlertMessage] = useState('');

    // 다시 불러오기 신호 (요청 취소 등 처리 후 증가)
    const [reloadKey, setReloadKey] = useState(0);
    const load = useCallback(() => setReloadKey(k => k + 1), []);

    useEffect(() => {
        if (!userId) return;
        let cancelled = false;
        (async () => {
            const list = await unionFetch<UnionSummary[]>(`/api/unions/clan/${clanId}?userId=${encodeURIComponent(userId)}`);
            let pending = 0;
            if (isOfficer) {
                const req = await unionFetch<{ received: UnionRequestItem[] }>(
                    `/api/unions/clan/${clanId}/requests?userId=${encodeURIComponent(userId)}`);
                pending = (req.data?.received || []).filter(r => r.apprStatCd === 'RQ').length;
            }
            if (cancelled) return;
            setUnions(list.data || []);
            setPendingReceived(pending);
            setLoaded(true);
        })();
        return () => { cancelled = true; };
    }, [clanId, userId, isOfficer, reloadKey]);

    // 비로그인, 또는 일반 밴드원이고 참여 중인 연합이 없으면 영역 자체를 보여주지 않음
    if (!userId || !loaded || (!isOfficer && unions.length === 0)) return null;

    // 이 밴드 기준으로 연합 나가기 (채팅방 소속 밴드와 관계없이 동작 - 여러 밴드의 간부인 경우 대비)
    const requestLeave = (u: UnionSummary) => {
        setConfirm({
            message: `우리 밴드가 [${u.unionNm}] 연합에서 나가시겠습니까?\n우리 밴드 소속 참여자는 채팅방에서 나가고, 우리 밴드가 만든 연합 합주방은 모두 종료됩니다.`,
            onConfirm: async () => {
                setConfirm(null);
                const res = await unionFetch(`/api/unions/${u.unionNo}/leave`, {
                    method: 'POST', body: { userId, cnNo: Number(clanId) },
                });
                if (!res.ok) setAlertMessage(res.message || '연합 나가기에 실패했습니다.');
                load();
            },
        });
    };

    const requestCancelAll = (u: UnionSummary) => {
        setConfirm({
            message: `[${u.unionNm}] 연합 요청을 취소하시겠습니까?`,
            onConfirm: async () => {
                setConfirm(null);
                const res = await unionFetch(`/api/unions/${u.unionNo}/cancel`, {
                    method: 'POST', body: { userId, cnNo: Number(clanId) },
                });
                if (!res.ok) setAlertMessage(res.message || '요청 취소에 실패했습니다.');
                load();
            },
        });
    };

    return (
        <section className="space-y-3">
            <div className="flex items-center justify-between">
                <h3 className="text-[16px] font-semibold text-[#0B1114]">밴드 연합</h3>
                {isOfficer && (
                    <button
                        onClick={() => navigate(`/main/clan/${clanId}/union/request`)}
                        className="flex items-center gap-1 h-8 px-3 rounded-lg border border-[#DDE3E6] bg-white hover:bg-gray-50 text-[#003C48] text-[12px] font-bold whitespace-nowrap transition-colors"
                    >
                        <FaPlus size={10} /> 연합 요청
                    </button>
                )}
            </div>

            {isOfficer && pendingReceived > 0 && (
                <button
                    onClick={() => navigate(`/main/clan/${clanId}/union/requests`)}
                    className="w-full flex items-center gap-2.5 px-3.5 py-3 rounded-[12px] bg-[#FFF6E8] border border-[#FFE2B8] text-left"
                >
                    <span className="w-7 h-7 rounded-full bg-[#FFB547] text-[#3D2600] text-[13px] font-extrabold flex items-center justify-center shrink-0">
                        {pendingReceived}
                    </span>
                    <span className="flex-1 text-[13px] font-bold text-[#6B3E00]">받은 연합 요청이 있어요</span>
                    <span className="text-[12px] font-bold text-[#6B3E00]">확인하기</span>
                    <FaChevronRight size={11} className="text-[#6B3E00]" />
                </button>
            )}

            {unions.length === 0 ? (
                <div className="bg-white border border-[#E5E5E5] rounded-[12px] p-5 text-center text-xs text-gray-500 leading-5">
                    아직 연합이 없어요.<br />다른 밴드와 연합해 함께 합주해 보세요.
                </div>
            ) : (
                <div className="space-y-3">
                    {unions.map(u => {
                        const active = u.unionStatCd === 'A';
                        const myStat = u.myBandApprStatCd;
                        return (
                            <article key={u.unionNo} className="bg-white border border-[#E5E5E5] rounded-[14px] p-4 space-y-3">
                                <div className="flex items-center justify-between gap-2">
                                    <h4 className="text-[15px] font-extrabold text-[#0B1114] truncate">{u.unionNm}</h4>
                                    <span className={`shrink-0 text-[11px] font-bold rounded-full px-2 py-0.5 ${active && myStat !== 'RQ' ? 'bg-[#E3F5E8] text-[#1E6B35]' : 'bg-[#FFF1DB] text-[#6B3E00]'}`}>
                                        {myStat === 'RQ' ? '우리 승인 대기' : active ? '진행중' : '승인 대기'}
                                    </span>
                                </div>

                                {/* 참여 밴드: 딥 스틸블루 실선 테두리 / 승인 대기 밴드: 연회색 점선 테두리 */}
                                <div className="flex flex-wrap gap-1.5">
                                    {u.bands.map(b => {
                                        const isMine = String(b.cnNo) === String(clanId);
                                        const pending = b.apprStatCd === 'RQ';
                                        return (
                                            <span
                                                key={b.cnNo}
                                                title={pending ? '승인 대기' : '참여'}
                                                className={`text-[12px] rounded-full px-2.5 py-[3px] bg-white border ${pending
                                                    ? 'border-dashed border-[#B8C2C8] text-[#6B7378]'
                                                    : 'border-solid border-[#3E6FA0] text-[#1F3550]'} ${isMine ? 'font-bold' : 'font-medium'}`}
                                            >
                                                {b.cnNm}
                                                {pending && <span className="sr-only"> (승인 대기)</span>}
                                            </span>
                                        );
                                    })}
                                </div>

                                {/* 우리 밴드가 아직 승인하지 않은 연합이면 진행 중이어도 승인 대기 안내만 표시 */}
                                {active && myStat !== 'RQ' ? (
                                    <div className="flex gap-3.5 text-[12px] text-gray-600">
                                        <span>채팅 참여 <b className="text-[#0B1114]">{u.chatMemberCnt}</b>명</span>
                                        <span>연합 합주방 <b className="text-[#0B1114]">{u.unionJamCnt}</b>개</span>
                                    </div>
                                ) : (
                                    <p className="text-[12px] text-gray-600">
                                        {myStat === 'RQ'
                                            ? '우리 밴드의 승인을 기다리고 있어요.'
                                            : '상대 밴드의 밴드장 또는 간부가 승인하면 연합 채팅방이 열립니다.'}
                                    </p>
                                )}

                                <div className="flex gap-2">
                                    {myStat === 'RQ' && isOfficer && (
                                        <button
                                            onClick={() => navigate(`/main/clan/${clanId}/union/requests`)}
                                            className="flex-1 h-11 rounded-[12px] border border-[#DDE3E6] bg-white text-[#003C48] text-[13px] font-bold flex items-center justify-center whitespace-nowrap"
                                        >
                                            요청 확인
                                        </button>
                                    )}
                                    {active && isOfficer && myStat === 'CN' && (
                                        <button
                                            onClick={() => navigate(`/main/clan/${clanId}/union/${u.unionNo}/add-band`)}
                                            className="flex-1 h-11 rounded-[12px] border border-[#DDE3E6] bg-white text-[#003C48] text-[13px] font-bold flex items-center justify-center gap-1 whitespace-nowrap"
                                        >
                                            <FaPlus size={10} /> 밴드 추가
                                        </button>
                                    )}
                                    {/* 이 밴드가 승인(참여)한 연합에서만 입장 버튼 표시 (다른 밴드 소속으로 참여 중이어도 여기서는 숨김) */}
                                    {active && myStat === 'CN' && u.chatMember && u.grpChatNo && (
                                        <button
                                            onClick={() => navigate(`/main/chat/group/${u.grpChatNo}`, { state: { roomNm: u.unionNm, roomType: 'GROUP' } })}
                                            className="flex-1 h-11 rounded-[12px] border border-[#DDE3E6] bg-white text-[#003C48] text-[13px] font-bold flex items-center justify-center gap-1 whitespace-nowrap"
                                        >
                                            <FaComments size={12} /> 연합 채팅방 입장
                                        </button>
                                    )}
                                    {!active && u.ownerBandOfficer && String(u.ownerCnNo) === String(clanId) && (
                                        <button
                                            onClick={() => requestCancelAll(u)}
                                            className="flex-1 h-11 rounded-[12px] border border-[#DDE3E6] bg-white text-gray-600 text-[13px] font-bold flex items-center justify-center whitespace-nowrap"
                                        >
                                            요청 취소
                                        </button>
                                    )}
                                </div>

                                {/* 이 밴드의 연합 나가기 (요청 밴드는 나갈 수 없고 해산만 가능) */}
                                {active && isOfficer && myStat === 'CN' && String(u.ownerCnNo) !== String(clanId) && (
                                    <div className="flex justify-end">
                                        <button
                                            onClick={() => requestLeave(u)}
                                            className="text-[12px] text-gray-500 hover:text-red-600 underline underline-offset-2 py-1"
                                        >
                                            연합 나가기
                                        </button>
                                    </div>
                                )}
                            </article>
                        );
                    })}
                </div>
            )}

            {isOfficer && (
                <button
                    onClick={() => navigate(`/main/clan/${clanId}/union/requests`)}
                    className="w-full text-right text-[12px] font-medium text-[#525252] hover:text-[#00BDF8]"
                >
                    연합 요청함 보기
                </button>
            )}

            <CommonModal
                isOpen={!!confirm}
                type="confirm"
                message={confirm?.message}
                onConfirm={() => confirm?.onConfirm()}
                onCancel={() => setConfirm(null)}
            />
            <CommonModal isOpen={!!alertMessage} type="alert" message={alertMessage} onConfirm={() => setAlertMessage('')} />
        </section>
    );
};

export default ClanUnionSection;
