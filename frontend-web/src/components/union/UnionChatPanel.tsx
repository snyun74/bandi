import React, { useCallback, useEffect, useState } from 'react';
import { createPortal } from 'react-dom';
import { useNavigate } from 'react-router-dom';
import { FaUserPlus, FaPlus, FaMusic, FaEllipsisH, FaTimes, FaLock } from 'react-icons/fa';
import CommonModal from '../common/CommonModal';
import DefaultProfile from '../common/DefaultProfile';
import { BAND_CHIP_STYLES, getUserId, unionFetch } from '../../utils/unionApi';
import type { UnionInviteCandidate, UnionMember, UnionSummary } from '../../utils/unionApi';

interface UnionChatPanelProps {
    grpChatNo: string;
    /** 해산된 연합 채팅방이면 true 전달 (채팅 입력 차단용) */
    onReadOnlyChange?: (readOnly: boolean) => void;
}

/**
 * 연합 채팅방 전용 패널 (일반 그룹 채팅방에서는 아무것도 표시하지 않음)
 * - 참여 밴드 표시, 멤버 초대(밴드장·간부, 자기 밴드 밴드원만), 밴드 추가, 연합 합주방 생성
 * - 관리: 참여자 보기·내보내기, 연합 나가기, 연합 해산
 */
const UnionChatPanel: React.FC<UnionChatPanelProps> = ({ grpChatNo, onReadOnlyChange }) => {
    const navigate = useNavigate();
    const userId = getUserId();

    const [union, setUnion] = useState<UnionSummary | null>(null);
    const [inviteOpen, setInviteOpen] = useState(false);
    const [candidates, setCandidates] = useState<UnionInviteCandidate[]>([]);
    const [picked, setPicked] = useState<string[]>([]);
    const [membersOpen, setMembersOpen] = useState(false);
    const [members, setMembers] = useState<UnionMember[]>([]);
    const [manageOpen, setManageOpen] = useState(false);
    const [busy, setBusy] = useState(false);
    const [alertMessage, setAlertMessage] = useState('');
    const [confirm, setConfirm] = useState<{ message: string; onConfirm: () => void } | null>(null);

    // 다시 불러오기 신호 (초대·내보내기·해산 후 증가)
    const [reloadKey, setReloadKey] = useState(0);
    const load = useCallback(() => setReloadKey(k => k + 1), []);

    useEffect(() => {
        let cancelled = false;
        (async () => {
            const res = await unionFetch<UnionSummary>(`/api/unions/by-chat/${grpChatNo}?userId=${encodeURIComponent(userId)}`);
            if (!cancelled) setUnion(res.ok && res.data ? res.data : null);
        })();
        return () => { cancelled = true; };
    }, [grpChatNo, userId, reloadKey]);

    // 해산된 연합이면 채팅 입력 차단 (서버에서도 전송을 거부함)
    const dissolved = union?.unionStatCd === 'D';
    useEffect(() => {
        onReadOnlyChange?.(dissolved);
    }, [dissolved, onReadOnlyChange]);

    if (!union) return null;

    const active = union.unionStatCd === 'A';
    const canManage = active && union.officer && union.myCnNo !== null;
    const bandStyle = (cnNo: number | null) => {
        const idx = union.bands.findIndex(b => b.cnNo === cnNo);
        return BAND_CHIP_STYLES[(idx < 0 ? 0 : idx) % BAND_CHIP_STYLES.length];
    };
    const myBand = union.bands.find(b => b.cnNo === union.myCnNo);

    // ---------- 초대 ----------
    const openInvite = async () => {
        const res = await unionFetch<UnionInviteCandidate[]>(
            `/api/unions/${union.unionNo}/invite-candidates?userId=${encodeURIComponent(userId)}`);
        if (!res.ok) {
            setAlertMessage(res.message || '밴드원 목록을 불러오지 못했습니다.');
            return;
        }
        setCandidates(res.data || []);
        setPicked([]);
        setInviteOpen(true);
    };

    const submitInvite = async () => {
        if (picked.length === 0) return;
        setBusy(true);
        const res = await unionFetch<{ invited: number }>(`/api/unions/${union.unionNo}/invite`, {
            method: 'POST', body: { userId, targetUserIds: picked },
        });
        setBusy(false);
        if (res.ok) {
            setInviteOpen(false);
            setAlertMessage(`${res.data?.invited ?? picked.length}명을 초대했습니다.`);
            load();
        } else {
            setAlertMessage(res.message || '초대에 실패했습니다.');
        }
    };

    // ---------- 참여자 / 내보내기 ----------
    const openMembers = async () => {
        setManageOpen(false);
        const res = await unionFetch<UnionMember[]>(`/api/unions/${union.unionNo}/members?userId=${encodeURIComponent(userId)}`);
        if (!res.ok) {
            setAlertMessage(res.message || '참여자를 불러오지 못했습니다.');
            return;
        }
        setMembers(res.data || []);
        setMembersOpen(true);
    };

    const kick = (m: UnionMember) => {
        setConfirm({
            message: `${m.userNickNm}님을 연합 채팅방에서 내보내시겠습니까?`,
            onConfirm: async () => {
                setConfirm(null);
                const res = await unionFetch(`/api/unions/${union.unionNo}/kick`, {
                    method: 'POST', body: { userId, targetUserId: m.userId },
                });
                if (!res.ok) setAlertMessage(res.message || '내보내기에 실패했습니다.');
                openMembers();
                load();
            },
        });
    };

    // ---------- 나가기 / 해산 ----------
    const leaveUnion = () => {
        setManageOpen(false);
        setConfirm({
            message: `${myBand?.cnNm || '우리 밴드'}이(가) [${union.unionNm}] 연합에서 나가시겠습니까?\n우리 밴드 소속 참여자는 채팅방에서 나가고, 우리 밴드가 만든 연합 합주방은 모두 종료됩니다.`,
            onConfirm: async () => {
                setConfirm(null);
                const res = await unionFetch(`/api/unions/${union.unionNo}/leave`, {
                    method: 'POST', body: { userId, cnNo: union.myCnNo },
                });
                if (res.ok) {
                    navigate('/main/chat/list');
                } else {
                    setAlertMessage(res.message || '연합 나가기에 실패했습니다.');
                }
            },
        });
    };

    const dissolveUnion = () => {
        setManageOpen(false);
        setConfirm({
            message: `[${union.unionNm}] 연합을 해산하시겠습니까?\n채팅 기록은 남지만 더 이상 메시지를 보낼 수 없고, 진행 중인 연합 합주방도 모두 종료됩니다.`,
            onConfirm: async () => {
                setConfirm(null);
                const res = await unionFetch(`/api/unions/${union.unionNo}/dissolve`, {
                    method: 'POST', body: { userId, cnNo: union.myCnNo },
                });
                if (!res.ok) setAlertMessage(res.message || '연합 해산에 실패했습니다.');
                load();
            },
        });
    };

    const isOwnerBandMember = union.myCnNo === union.ownerCnNo;

    return (
        <div className="flex-none bg-white border-b border-gray-200">
            {/* 연합 표시 + 참여 인원 (참여 밴드 목록은 [⋯] > 참여자 보기에서 확인) */}
            <div className="flex items-center gap-1.5 px-4 pt-1 pb-2">
                <span className="shrink-0 text-[10px] font-extrabold text-white bg-[#003C48] rounded px-1.5 py-0.5">연합</span>
                <span className="text-[12px] text-gray-600">참여 <b className="text-[#0B1114]">{union.chatMemberCnt}</b>명</span>
            </div>

            {/* 일반 밴드원은 채팅만 참여 (관리 버튼 줄 자체를 표시하지 않음) */}
            {active && !canManage ? null : active ? (
                <div className="grid grid-cols-[repeat(3,minmax(0,1fr))_44px] gap-1.5 px-3 pb-3">
                    <button onClick={openInvite} className="h-10 rounded-[10px] border border-[#DDE3E6] bg-white hover:bg-gray-50 text-[#003C48] text-[12px] font-bold flex items-center justify-center gap-1 whitespace-nowrap px-1">
                        <FaUserPlus size={12} className="hidden min-[360px]:inline" /> 멤버 초대
                    </button>
                    <button
                        onClick={() => navigate(`/main/clan/${union.myCnNo}/union/${union.unionNo}/add-band`)}
                        className="h-10 rounded-[10px] border border-[#DDE3E6] bg-white hover:bg-gray-50 text-[#003C48] text-[12px] font-bold flex items-center justify-center gap-1 whitespace-nowrap px-1"
                    >
                        <FaPlus size={10} className="hidden min-[360px]:inline" /> 밴드 추가
                    </button>
                    {/* 연합 합주방 만들기: 밴드장·간부만 */}
                    <button
                        onClick={() => navigate(`/main/clan/jam/${union.myCnNo}/create?unionNo=${union.unionNo}`)}
                        className="h-10 rounded-[10px] border border-[#DDE3E6] bg-white hover:bg-gray-50 text-[#003C48] text-[12px] font-bold flex items-center justify-center gap-1 whitespace-nowrap px-1"
                    >
                        <FaMusic size={11} className="hidden min-[360px]:inline" /> 합주방 만들기
                    </button>
                    <button onClick={() => setManageOpen(true)} aria-label="연합 메뉴" className="h-10 rounded-[10px] border border-[#DDE3E6] bg-white hover:bg-gray-50 text-gray-600 flex items-center justify-center">
                        <FaEllipsisH size={14} />
                    </button>
                </div>
            ) : (
                <p className="mx-3 mb-3 px-3 py-2 rounded-[10px] bg-[#EEF2F4] text-[12px] text-gray-600 flex items-center gap-1.5">
                    <FaLock size={11} /> {union.unionStatCd === 'D' ? '해산된 연합입니다. 대화 기록만 볼 수 있어요.' : '승인 대기 중인 연합입니다.'}
                </p>
            )}

            {/*
              아래 창들은 채팅방 영역(z-40 고정 레이어) 밖, document.body 에 띄움.
              채팅방 안에 두면 하단 메뉴바(z-50)에 가려 아래쪽 버튼이 보이지 않음.
            */}
            {createPortal(<>
            {/* 연합 메뉴 */}
            {manageOpen && (
                <div className="fixed inset-0 z-[1000] flex items-end sm:items-center justify-center bg-black/40" onClick={() => setManageOpen(false)}>
                    <div className="bg-white w-full sm:max-w-sm rounded-t-3xl sm:rounded-3xl p-4 pb-[calc(24px+var(--safe-bottom,0px))] sm:pb-6 space-y-1 max-h-[85vh] overflow-y-auto" onClick={e => e.stopPropagation()}>
                        <p className="px-2 pb-2 text-[13px] font-bold text-gray-500">{union.unionNm}</p>
                        <button onClick={openMembers} className="w-full text-left px-3 py-3 rounded-xl hover:bg-gray-50 text-[15px] font-semibold text-[#0B1114]">참여자 보기</button>
                        {canManage && !isOwnerBandMember && (
                            <button onClick={leaveUnion} className="w-full text-left px-3 py-3 rounded-xl hover:bg-gray-50 text-[15px] font-semibold text-red-600">우리 밴드 연합 나가기</button>
                        )}
                        {canManage && isOwnerBandMember && (
                            <p className="px-3 py-2 text-[12px] leading-[18px] text-gray-500">
                                {myBand?.cnNm || '우리 밴드'}은(는) 연합을 요청한 밴드라 나갈 수 없어요. 해산을 이용해 주세요.
                                다른 밴드의 간부도 맡고 있다면 그 밴드 상세 화면에서 [연합 나가기]를 할 수 있어요.
                            </p>
                        )}
                        {active && union.ownerBandOfficer && (
                            <button onClick={dissolveUnion} className="w-full text-left px-3 py-3 rounded-xl hover:bg-gray-50 text-[15px] font-semibold text-red-600">연합 해산</button>
                        )}
                        <button onClick={() => setManageOpen(false)} className="w-full mt-2 h-12 rounded-xl bg-[#EEF2F4] text-gray-600 text-[14px] font-bold">닫기</button>
                    </div>
                </div>
            )}

            {/* 멤버 초대 */}
            {inviteOpen && (
                <div className="fixed inset-0 z-[1000] flex items-end sm:items-center justify-center bg-black/50" onClick={() => !busy && setInviteOpen(false)}>
                    <div className="bg-white w-full sm:max-w-md rounded-t-3xl sm:rounded-3xl px-5 pt-3 pb-[calc(24px+var(--safe-bottom,0px))] sm:pb-6 flex flex-col gap-3 max-h-[85vh]" onClick={e => e.stopPropagation()}>
                        <div className="flex items-center justify-between">
                            <h2 className="text-[19px] font-extrabold text-[#0B1114]">멤버 초대</h2>
                            <button onClick={() => setInviteOpen(false)} className="w-11 h-11 -mr-2.5 flex items-center justify-center text-gray-500" aria-label="닫기"><FaTimes size={18} /></button>
                        </div>
                        <div className="flex items-center gap-2.5 px-3.5 py-3 rounded-xl bg-[#003C48] text-white">
                            <FaLock size={14} className="text-[#9FD8EA] shrink-0" />
                            <div>
                                <p className="text-[13px] font-extrabold">{myBand?.cnNm || '우리 밴드'} 밴드원만 초대할 수 있어요</p>
                                <p className="text-[11px] text-[#CFE9F2]">다른 밴드 밴드원은 각 밴드의 밴드장·간부가 초대합니다</p>
                            </div>
                        </div>
                        <ul className="flex-1 min-h-0 overflow-y-auto border border-gray-200 rounded-[14px] divide-y divide-gray-100">
                            {candidates.length === 0 ? (
                                <li className="p-5 text-center text-[13px] text-gray-500">초대할 수 있는 밴드원이 없습니다.</li>
                            ) : candidates.map(c => {
                                const locked = c.status !== 'NONE';
                                const checked = picked.includes(c.userId);
                                return (
                                    <li key={c.userId}>
                                        <label className={`flex items-center gap-3 px-3.5 py-2.5 min-h-[56px] ${locked ? 'bg-[#FAFBFC]' : checked ? 'bg-[#F4FBFE] cursor-pointer' : 'cursor-pointer'}`}>
                                            <span className="w-9 h-9 rounded-full bg-gray-200 overflow-hidden shrink-0">
                                                {c.profileUrl ? <img src={c.profileUrl} alt="" className="w-full h-full object-cover" /> : <DefaultProfile type="user" iconSize={14} />}
                                            </span>
                                            <span className="flex-1 min-w-0">
                                                <span className="block text-[14px] font-bold text-[#0B1114] truncate">{c.userNickNm}</span>
                                                <span className="block text-[11px] text-gray-500">{c.roleNm}</span>
                                            </span>
                                            {locked ? (
                                                <span className="text-[11px] font-bold text-gray-600 bg-[#EEF2F4] rounded-full px-2 py-0.5">
                                                    {c.status === 'IN_CHAT' ? '참여 중' : `${c.otherCnNm || '다른 밴드'}로 참여 중`}
                                                </span>
                                            ) : (
                                                <input
                                                    type="checkbox"
                                                    checked={checked}
                                                    onChange={() => setPicked(prev => (prev.includes(c.userId) ? prev.filter(p => p !== c.userId) : [...prev, c.userId]))}
                                                    aria-label={`${c.userNickNm} 초대`}
                                                    className="w-5 h-5 accent-[#00A3D9]"
                                                />
                                            )}
                                        </label>
                                    </li>
                                );
                            })}
                        </ul>
                        <button
                            onClick={submitInvite}
                            disabled={busy || picked.length === 0}
                            className="shrink-0 h-[52px] rounded-[14px] bg-[#00BDF8] text-[#003C48] text-[15px] font-extrabold disabled:opacity-50"
                        >
                            {busy ? '초대 중...' : `${picked.length}명 초대하기`}
                        </button>
                    </div>
                </div>
            )}

            {/* 참여자 */}
            {membersOpen && (
                <div className="fixed inset-0 z-[1000] flex items-center justify-center p-4 bg-black/50" onClick={() => setMembersOpen(false)}>
                    <div className="bg-white rounded-3xl w-full max-w-sm max-h-[80vh] flex flex-col overflow-hidden" onClick={e => e.stopPropagation()}>
                        <div className="p-5 border-b border-gray-100 flex items-center justify-between">
                            <h3 className="text-[14px] font-bold text-gray-900">연합 참여자 ({members.length})</h3>
                            <button onClick={() => setMembersOpen(false)} className="text-gray-400" aria-label="닫기"><FaTimes size={18} /></button>
                        </div>
                        <ul className="overflow-y-auto p-2">
                            {members.map(m => (
                                <li key={m.userId} className="flex items-center gap-3 p-3 border-b border-gray-50 last:border-0">
                                    <span className="w-10 h-10 rounded-full bg-gray-200 overflow-hidden shrink-0">
                                        {m.profileUrl ? <img src={m.profileUrl} alt="" className="w-full h-full object-cover" /> : <DefaultProfile type="user" iconSize={16} />}
                                    </span>
                                    <span className="flex-1 min-w-0">
                                        <span className="block text-[14px] font-bold text-[#003C48] truncate">
                                            {m.userNickNm}{m.userId === userId && <span className="text-[10px] text-gray-400 font-normal ml-1">(나)</span>}
                                        </span>
                                        <span className="flex items-center gap-1 mt-0.5">
                                            <span className={`text-[10px] font-bold rounded-full px-1.5 py-0.5 ${bandStyle(m.cnNo)}`}>{m.cnNm}</span>
                                            {m.chatRoleCd === 'OWNER' && <span className="text-[10px] font-bold text-[#006F94]">방장</span>}
                                            {m.officer && <span className="text-[10px] text-gray-500">밴드장·간부</span>}
                                        </span>
                                    </span>
                                    {m.kickable && (
                                        <button onClick={() => kick(m)} className="shrink-0 h-8 px-3 rounded-full bg-red-50 text-red-500 text-[12px] font-bold">내보내기</button>
                                    )}
                                </li>
                            ))}
                        </ul>
                    </div>
                </div>
            )}

            <CommonModal
                isOpen={!!confirm}
                type="confirm"
                message={confirm?.message}
                onConfirm={() => confirm?.onConfirm()}
                onCancel={() => setConfirm(null)}
            />
            <CommonModal isOpen={!!alertMessage} type="alert" message={alertMessage} onConfirm={() => setAlertMessage('')} />
            </>, document.body)}
        </div>
    );
};

export default UnionChatPanel;
