import React, { useEffect, useMemo, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { FaChevronLeft, FaSearch, FaTimes } from 'react-icons/fa';
import CommonModal from '../components/common/CommonModal';
import { APPR_LABEL, getUserId, unionFetch } from '../utils/unionApi';
import type { UnionBandCandidate, UnionSummary } from '../utils/unionApi';

const NAME_MAX = 100;
const DESC_MAX = 2000;
const TARGET_MAX = 10;

/**
 * 연합 요청하기 (/main/clan/:clanId/union/request)
 * 기존 연합에 밴드 추가 (/main/clan/:clanId/union/:unionNo/add-band)
 * - 요청·추가는 밴드장·간부만 가능 (서버에서 다시 확인)
 */
const UnionRequestPage: React.FC = () => {
    const navigate = useNavigate();
    const { clanId, unionNo } = useParams<{ clanId: string; unionNo?: string }>();
    const isAddMode = !!unionNo;
    const userId = getUserId();

    const [union, setUnion] = useState<UnionSummary | null>(null);
    const [unionNm, setUnionNm] = useState('');
    const [unionDesc, setUnionDesc] = useState('');
    const [keyword, setKeyword] = useState('');
    const [query, setQuery] = useState('');
    const [candidates, setCandidates] = useState<UnionBandCandidate[]>([]);
    const [selected, setSelected] = useState<UnionBandCandidate[]>([]);
    const [saving, setSaving] = useState(false);
    const [alertMessage, setAlertMessage] = useState('');
    const [doneMessage, setDoneMessage] = useState('');

    // 밴드 추가 모드: 대상 연합 정보
    useEffect(() => {
        if (!isAddMode || !clanId) return;
        (async () => {
            const res = await unionFetch<UnionSummary[]>(`/api/unions/clan/${clanId}?userId=${encodeURIComponent(userId)}`);
            const found = (res.data || []).find(u => String(u.unionNo) === String(unionNo));
            if (found) setUnion(found);
            else setAlertMessage('연합 정보를 찾을 수 없습니다.');
        })();
    }, [isAddMode, clanId, unionNo, userId]);

    // 밴드 검색 (입력 후 0.3초)
    useEffect(() => {
        const timer = window.setTimeout(() => setQuery(keyword.trim()), 300);
        return () => window.clearTimeout(timer);
    }, [keyword]);

    useEffect(() => {
        if (!clanId) return;
        (async () => {
            const params = new URLSearchParams({ cnNo: clanId, keyword: query });
            if (isAddMode && unionNo) params.append('unionNo', unionNo);
            const res = await unionFetch<UnionBandCandidate[]>(`/api/unions/bands/search?${params.toString()}`);
            setCandidates(res.data || []);
        })();
    }, [clanId, query, isAddMode, unionNo]);

    const selectedNos = useMemo(() => new Set(selected.map(s => s.cnNo)), [selected]);

    // 이미 참여 중(CN)이거나 승인 대기(RQ)인 밴드는 선택 불가
    const isLocked = (c: UnionBandCandidate) => c.unionApprStatCd === 'CN' || c.unionApprStatCd === 'RQ';

    const toggle = (c: UnionBandCandidate) => {
        if (isLocked(c)) return;
        setSelected(prev => {
            if (prev.some(p => p.cnNo === c.cnNo)) return prev.filter(p => p.cnNo !== c.cnNo);
            if (prev.length >= TARGET_MAX) {
                setAlertMessage(`한 번에 최대 ${TARGET_MAX}개 밴드까지 요청할 수 있습니다.`);
                return prev;
            }
            return [...prev, c];
        });
    };

    const handleSubmit = async () => {
        if (!userId) {
            setAlertMessage('로그인이 필요한 서비스입니다.');
            return;
        }
        if (!isAddMode && !unionNm.trim()) {
            setAlertMessage('연합 이름을 입력해 주세요.');
            return;
        }
        if (selected.length === 0) {
            setAlertMessage('함께할 밴드를 선택해 주세요.');
            return;
        }
        setSaving(true);
        const targetCnNos = selected.map(s => s.cnNo);
        const res = isAddMode
            ? await unionFetch(`/api/unions/${unionNo}/bands`, {
                method: 'POST', body: { userId, cnNo: Number(clanId), targetCnNos },
            })
            : await unionFetch(`/api/unions`, {
                method: 'POST',
                body: { userId, cnNo: Number(clanId), unionNm: unionNm.trim(), unionDesc: unionDesc.trim(), targetCnNos },
            });
        setSaving(false);
        if (res.ok) {
            setDoneMessage(`${selected.length}개 밴드에 ${isAddMode ? '추가 ' : '연합 '}요청을 보냈습니다.\n상대 밴드의 밴드장 또는 간부가 승인하면 알려드려요.`);
        } else {
            setAlertMessage(res.message || '요청에 실패했습니다.');
        }
    };

    const submitLabel = selected.length > 0
        ? `${selected.length}개 밴드에 ${isAddMode ? '추가' : '연합'} 요청 보내기`
        : `${isAddMode ? '추가' : '연합'} 요청 보내기`;

    return (
        <div className="flex flex-col min-h-screen bg-white font-['Pretendard'] pb-28">
            <div className="sticky top-0 z-20 bg-white border-b border-gray-100 px-4 py-3.5 flex items-center gap-3">
                <button onClick={() => navigate(-1)} className="p-1 -ml-1 text-[#2F2F31]" aria-label="뒤로가기">
                    <FaChevronLeft size={18} />
                </button>
                <h1 className="text-[18px] font-bold text-[#0B1114]">{isAddMode ? '연합에 밴드 추가' : '연합 요청하기'}</h1>
            </div>

            <div className="p-5 space-y-5 max-w-lg mx-auto w-full">
                {isAddMode ? (
                    <>
                        {union && (
                            <div className="border border-gray-200 rounded-[14px] p-4 bg-[#FAFBFC] space-y-2.5">
                                <div className="flex items-center gap-1.5">
                                    <span className="text-[10px] font-extrabold text-white bg-[#003C48] rounded px-1.5 py-0.5">연합</span>
                                    <span className="text-[15px] font-extrabold text-[#0B1114]">{union.unionNm}</span>
                                </div>
                                <div className="flex flex-wrap gap-1.5">
                                    {union.bands.map(b => (
                                        <span key={b.cnNo} className={`text-[12px] font-semibold rounded-full px-2.5 py-1 ${b.apprStatCd === 'CN' ? 'bg-[#E3F5E8] text-[#1E6B35]' : 'bg-[#FFF1DB] text-[#6B3E00]'}`}>
                                            {b.cnNm} · {b.owner ? '요청' : APPR_LABEL[b.apprStatCd] || b.apprStatCd}
                                        </span>
                                    ))}
                                </div>
                            </div>
                        )}
                        <p className="text-[12px] leading-5 text-[#24505C] bg-[#F1F8FB] rounded-[12px] px-3.5 py-3">
                            새 연합을 만드는 것이 아니라 <b>이 연합에 밴드를 추가</b>하는 요청입니다. 추가된 밴드가 승인하면 그 밴드의 밴드장·간부가 연합 채팅방에 바로 들어옵니다.
                        </p>
                    </>
                ) : (
                    <>
                        <p className="text-[12px] leading-5 text-[#24505C] bg-[#F1F8FB] rounded-[12px] px-3.5 py-3">
                            요청받은 밴드의 밴드장 또는 간부가 승인하면 연합 채팅방이 열리고, 각 밴드의 밴드장·간부가 자동으로 참여합니다.
                        </p>
                        <div className="space-y-2">
                            <label htmlFor="union-nm" className="block text-[13px] font-bold text-[#0B1114]">
                                연합 이름 <span className="text-red-600">*</span>
                            </label>
                            <input
                                id="union-nm"
                                value={unionNm}
                                maxLength={NAME_MAX}
                                onChange={e => setUnionNm(e.target.value)}
                                placeholder="예) 겨울 연합 공연 준비"
                                className="w-full h-12 rounded-xl border-[1.5px] border-gray-200 focus:border-[#00BDF8] px-3.5 text-[15px] focus:outline-none"
                            />
                        </div>
                        <div className="space-y-2">
                            <label htmlFor="union-desc" className="block text-[13px] font-bold text-[#0B1114]">연합 소개 · 합주 목적</label>
                            <textarea
                                id="union-desc"
                                rows={3}
                                value={unionDesc}
                                maxLength={DESC_MAX}
                                onChange={e => setUnionDesc(e.target.value)}
                                placeholder="어떤 합주를 함께하고 싶은지 알려 주세요"
                                className="w-full rounded-xl border-[1.5px] border-gray-200 focus:border-[#00BDF8] px-3.5 py-3 text-[14px] leading-[21px] focus:outline-none resize-none"
                            />
                        </div>
                    </>
                )}

                {/* 밴드 선택 */}
                <div className="space-y-2">
                    <span className="block text-[13px] font-bold text-[#0B1114]">
                        {isAddMode ? '추가할 밴드' : '함께할 밴드'} <span className="text-gray-500 font-medium">(여러 밴드 선택 가능)</span>
                    </span>
                    <div className="relative">
                        <label htmlFor="union-band-search" className="sr-only">밴드 검색</label>
                        <input
                            id="union-band-search"
                            type="search"
                            value={keyword}
                            onChange={e => setKeyword(e.target.value)}
                            placeholder="밴드 이름으로 검색"
                            className="w-full h-11 rounded-xl bg-[#F1F4F5] pl-10 pr-4 text-[14px] focus:outline-none focus:ring-2 focus:ring-[#00BDF8]"
                        />
                        <FaSearch className="absolute left-3.5 top-1/2 -translate-y-1/2 text-gray-400" size={14} />
                    </div>

                    {selected.length > 0 && (
                        <div className="flex flex-wrap gap-1.5">
                            {selected.map(s => (
                                <span key={s.cnNo} className="inline-flex items-center gap-1 text-[12px] font-bold text-[#003C48] bg-[#CDEFFB] rounded-full pl-3 pr-1 py-1">
                                    {s.cnNm}
                                    <button onClick={() => toggle(s)} className="w-5 h-5 flex items-center justify-center" aria-label={`${s.cnNm} 선택 해제`}>
                                        <FaTimes size={10} />
                                    </button>
                                </span>
                            ))}
                        </div>
                    )}

                    <ul className="border border-gray-200 rounded-[12px] overflow-hidden divide-y divide-gray-100">
                        {candidates.length === 0 ? (
                            <li className="p-5 text-center text-[13px] text-gray-500">검색 결과가 없습니다.</li>
                        ) : candidates.map(c => {
                            const locked = isLocked(c);
                            const checked = selectedNos.has(c.cnNo);
                            return (
                                <li key={c.cnNo}>
                                    <label className={`flex items-center gap-3 px-3.5 py-2.5 min-h-[56px] ${locked ? 'bg-[#FAFBFC] opacity-75' : checked ? 'bg-[#F4FBFE] cursor-pointer' : 'cursor-pointer'}`}>
                                        <span className="w-9 h-9 rounded-[10px] bg-[#EEF2F4] text-[#003C48] text-[14px] font-extrabold flex items-center justify-center shrink-0">
                                            {c.cnNm?.charAt(0)}
                                        </span>
                                        <span className="flex-1 min-w-0">
                                            <span className="block text-[14px] font-bold text-[#0B1114] truncate">{c.cnNm}</span>
                                            <span className="block text-[11px] text-gray-500">
                                                밴드원 {c.memberCnt}명{['RJ', 'RC', 'LV'].includes(c.unionApprStatCd || '') ? ` · 이전 ${APPR_LABEL[c.unionApprStatCd || '']}` : ''}
                                            </span>
                                        </span>
                                        {locked ? (
                                            <span className="text-[11px] font-bold text-gray-600 bg-[#EEF2F4] rounded-full px-2 py-0.5">
                                                {c.unionApprStatCd === 'CN' ? '참여 중' : '승인 대기'}
                                            </span>
                                        ) : (
                                            <input
                                                type="checkbox"
                                                checked={checked}
                                                onChange={() => toggle(c)}
                                                aria-label={`${c.cnNm} 선택`}
                                                className="w-5 h-5 accent-[#00A3D9]"
                                            />
                                        )}
                                    </label>
                                </li>
                            );
                        })}
                    </ul>
                    {isAddMode && (
                        <p className="text-[11px] leading-[17px] text-gray-500">이미 참여 중이거나 승인 대기 중인 밴드는 다시 요청할 수 없어요. 거절·취소·나간 밴드는 다시 요청할 수 있어요.</p>
                    )}
                </div>
            </div>

            <div className="fixed left-0 right-0 bottom-[calc(var(--nav-height,56px)+var(--safe-bottom,0px))] px-4 py-3 bg-white border-t border-gray-100 z-30">
                <button
                    onClick={handleSubmit}
                    disabled={saving}
                    className="max-w-lg mx-auto w-full h-[52px] rounded-[14px] bg-[#00BDF8] hover:bg-[#00aadd] text-[#003C48] font-extrabold text-[15px] disabled:opacity-60 block"
                >
                    {saving ? '요청 중...' : submitLabel}
                </button>
            </div>

            <CommonModal isOpen={!!alertMessage} type="alert" message={alertMessage} onConfirm={() => setAlertMessage('')} />
            <CommonModal
                isOpen={!!doneMessage}
                type="alert"
                message={doneMessage}
                onConfirm={() => {
                    setDoneMessage('');
                    navigate(-1);
                }}
            />
        </div>
    );
};

export default UnionRequestPage;
