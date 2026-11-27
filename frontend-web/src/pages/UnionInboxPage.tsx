import React, { useCallback, useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { FaChevronLeft } from 'react-icons/fa';
import CommonModal from '../components/common/CommonModal';
import { formatDtime, getUserId, unionFetch } from '../utils/unionApi';
import type { UnionRequestItem, UnionSummary } from '../utils/unionApi';

type Tab = 'received' | 'sent';

/**
 * 연합 요청함 (/main/clan/:clanId/union/requests) - 밴드장·간부 전용
 * - 받은 요청: 승인(채팅방 참여) / 거절
 * - 보낸 요청: 우리 밴드가 시작한 연합의 밴드별 상태, 대기 중인 요청 취소
 */
const UnionInboxPage: React.FC = () => {
    const navigate = useNavigate();
    const { clanId } = useParams<{ clanId: string }>();
    const userId = getUserId();

    const [tab, setTab] = useState<Tab>('received');
    const [received, setReceived] = useState<UnionRequestItem[]>([]);
    const [sent, setSent] = useState<UnionRequestItem[]>([]);
    const [loading, setLoading] = useState(true);
    const [busy, setBusy] = useState(false);
    const [errorMessage, setErrorMessage] = useState('');
    const [alertMessage, setAlertMessage] = useState('');
    const [confirm, setConfirm] = useState<{ message: string; onConfirm: () => void } | null>(null);

    // 다시 불러오기 신호 (승인·거절·취소 후 증가)
    const [reloadKey, setReloadKey] = useState(0);
    const load = useCallback(() => setReloadKey(k => k + 1), []);

    useEffect(() => {
        if (!clanId) return;
        let cancelled = false;
        (async () => {
            const res = await unionFetch<{ received: UnionRequestItem[]; sent: UnionRequestItem[] }>(
                `/api/unions/clan/${clanId}/requests?userId=${encodeURIComponent(userId)}`);
            if (cancelled) return;
            if (res.ok && res.data) {
                setReceived(res.data.received || []);
                setSent(res.data.sent || []);
                setErrorMessage('');
            } else {
                setErrorMessage(res.message || '요청함을 불러오지 못했습니다.');
            }
            setLoading(false);
        })();
        return () => { cancelled = true; };
    }, [clanId, userId, reloadKey]);

    const approve = (item: UnionRequestItem) => {
        setConfirm({
            message: `[${item.unionNm}] 연합을 승인하시겠습니까?\n우리 밴드의 밴드장·간부가 연합 채팅방에 참여합니다.`,
            onConfirm: async () => {
                setConfirm(null);
                setBusy(true);
                const res = await unionFetch<UnionSummary>(`/api/unions/${item.unionNo}/approve`, {
                    method: 'POST', body: { userId, cnNo: Number(clanId) },
                });
                setBusy(false);
                if (res.ok && res.data?.grpChatNo) {
                    navigate(`/main/chat/group/${res.data.grpChatNo}`, { state: { roomNm: res.data.unionNm, roomType: 'GROUP' } });
                } else {
                    setAlertMessage(res.message || '승인에 실패했습니다.');
                    load();
                }
            },
        });
    };

    const reject = (item: UnionRequestItem) => {
        setConfirm({
            message: `[${item.unionNm}] 연합 요청을 거절하시겠습니까?`,
            onConfirm: async () => {
                setConfirm(null);
                setBusy(true);
                const res = await unionFetch(`/api/unions/${item.unionNo}/reject`, {
                    method: 'POST', body: { userId, cnNo: Number(clanId) },
                });
                setBusy(false);
                if (!res.ok) setAlertMessage(res.message || '거절에 실패했습니다.');
                load();
            },
        });
    };

    const cancelTarget = (item: UnionRequestItem, targetCnNo: number, targetCnNm: string) => {
        setConfirm({
            message: `${targetCnNm}에 보낸 요청을 취소하시겠습니까?`,
            onConfirm: async () => {
                setConfirm(null);
                setBusy(true);
                const res = await unionFetch(`/api/unions/${item.unionNo}/cancel`, {
                    method: 'POST', body: { userId, cnNo: Number(clanId), targetCnNo },
                });
                setBusy(false);
                if (!res.ok) setAlertMessage(res.message || '요청 취소에 실패했습니다.');
                load();
            },
        });
    };

    const pendingReceived = received.filter(r => r.apprStatCd === 'RQ');
    const processedReceived = received.filter(r => r.apprStatCd !== 'RQ');

    // 밴드 상세 '밴드 연합'과 동일: 참여(승인) 밴드는 딥 스틸블루 실선, 승인 대기 밴드는 연회색 점선, 우리 밴드는 굵게
    const BandChips: React.FC<{ item: UnionRequestItem }> = ({ item }) => (
        <div className="flex flex-wrap gap-1.5">
            {item.bands.map(b => {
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
                        <span className="sr-only">{pending ? ' (승인 대기)' : ' (참여)'}</span>
                    </span>
                );
            })}
        </div>
    );

    return (
        <div className="flex flex-col min-h-screen bg-[#F7F9FC] font-['Pretendard'] pb-20">
            <div className="sticky top-0 z-20 bg-white border-b border-gray-100">
                <div className="px-4 py-3.5 flex items-center gap-3">
                    <button onClick={() => navigate(-1)} className="p-1 -ml-1 text-[#2F2F31]" aria-label="뒤로가기">
                        <FaChevronLeft size={18} />
                    </button>
                    <div>
                        <h1 className="text-[18px] font-bold text-[#0B1114]">연합 요청함</h1>
                        <p className="text-[11px] text-gray-500">밴드장·간부 전용</p>
                    </div>
                </div>
                <div role="tablist" className="flex px-4">
                    {([['received', `받은 요청${pendingReceived.length ? ` ${pendingReceived.length}` : ''}`], ['sent', '보낸 요청']] as const).map(([key, label]) => (
                        <button
                            key={key}
                            role="tab"
                            aria-selected={tab === key}
                            onClick={() => setTab(key)}
                            className={`flex-1 h-11 text-[14px] border-b-[2.5px] ${tab === key ? 'border-[#003C48] font-extrabold text-[#0B1114]' : 'border-transparent font-semibold text-gray-500'}`}
                        >
                            {label}
                        </button>
                    ))}
                </div>
            </div>

            <div className="p-4 space-y-3 max-w-lg mx-auto w-full">
                {loading ? (
                    <div className="py-10 text-center text-xs text-gray-400">불러오는 중...</div>
                ) : errorMessage ? (
                    <div className="bg-white rounded-[12px] p-6 text-center text-sm text-gray-600 border border-gray-200">{errorMessage}</div>
                ) : tab === 'received' ? (
                    <>
                        {pendingReceived.length === 0 && (
                            <div className="bg-white rounded-[12px] p-6 text-center text-sm text-gray-500 border border-gray-200">대기 중인 연합 요청이 없습니다.</div>
                        )}
                        {pendingReceived.map(item => (
                            <article key={item.unionNo} className="bg-white border border-gray-200 rounded-2xl p-4 space-y-3">
                                <div className="flex items-center gap-2.5">
                                    <span className="w-10 h-10 rounded-xl bg-[#003C48] text-white text-[15px] font-extrabold flex items-center justify-center shrink-0">
                                        {item.requestCnNm?.charAt(0)}
                                    </span>
                                    <div className="flex-1 min-w-0">
                                        <p className="text-[12px] text-gray-600"><b className="text-[#0B1114]">{item.requestCnNm}</b>에서 연합을 요청했어요</p>
                                        <p className="text-[11px] text-gray-500">요청 {item.requestUserNickNm} · {formatDtime(item.requestDtime)}</p>
                                    </div>
                                </div>
                                <div>
                                    <h2 className="text-[16px] font-extrabold text-[#0B1114]">{item.unionNm}</h2>
                                    {item.unionDesc && <p className="text-[13px] leading-5 text-gray-700 whitespace-pre-wrap mt-1">{item.unionDesc}</p>}
                                </div>
                                <div className="rounded-xl bg-[#F5F7F8] p-3 space-y-1.5">
                                    <span className="text-[12px] font-bold text-gray-600">연합 참여 현황</span>
                                    <BandChips item={item} />
                                </div>
                                <p className="text-[12px] text-gray-600">
                                    승인하면 우리 밴드의 밴드장·간부가 {item.unionStatCd === 'A' ? '이미 열린' : '새로 열리는'} 연합 채팅방에 참여합니다.
                                </p>
                                <div className="flex gap-2">
                                    <button disabled={busy} onClick={() => reject(item)} className="flex-1 basis-0 h-12 rounded-xl border border-gray-200 bg-white text-gray-600 text-[14px] font-bold whitespace-nowrap disabled:opacity-50">거절</button>
                                    <button disabled={busy} onClick={() => approve(item)} className="flex-1 basis-0 h-12 rounded-xl bg-[#00BDF8] text-[#003C48] text-[14px] font-extrabold whitespace-nowrap disabled:opacity-50">승인하고 참여하기</button>
                                </div>
                            </article>
                        ))}

                        {processedReceived.length > 0 && (
                            <>
                                <p className="text-[12px] font-bold text-gray-500 px-1 pt-1">처리한 요청</p>
                                {processedReceived.map(item => (
                                    <div key={`p-${item.unionNo}`} className="bg-white border border-gray-200 rounded-2xl px-4 py-3.5 flex items-center gap-2.5">
                                        <div className="flex-1 min-w-0">
                                            <p className="text-[14px] font-bold text-[#2F2F31] truncate">{item.unionNm}</p>
                                            <p className="text-[11px] text-gray-500">{item.requestCnNm} 요청 · {formatDtime(item.requestDtime)}</p>
                                        </div>
                                        <span className={`text-[11px] font-bold rounded-full px-2 py-0.5 ${item.apprStatCd === 'CN' ? 'bg-[#E3F5E8] text-[#1E6B35]' : 'bg-[#EEF2F4] text-gray-600'}`}>
                                            {item.apprStatCd === 'CN' ? '승인함' : '거절함'}
                                        </span>
                                    </div>
                                ))}
                            </>
                        )}
                    </>
                ) : (
                    <>
                        {sent.length === 0 && (
                            <div className="bg-white rounded-[12px] p-6 text-center text-sm text-gray-500 border border-gray-200">보낸 연합 요청이 없습니다.</div>
                        )}
                        {sent.map(item => (
                            <article key={item.unionNo} className="bg-white border border-gray-200 rounded-2xl p-4 space-y-3">
                                <div className="flex items-center justify-between gap-2">
                                    <h2 className="text-[15px] font-extrabold text-[#0B1114] truncate">{item.unionNm}</h2>
                                    <span className={`shrink-0 text-[11px] font-bold rounded-full px-2 py-0.5 ${item.unionStatCd === 'A' ? 'bg-[#E3F5E8] text-[#1E6B35]' : 'bg-[#FFF1DB] text-[#6B3E00]'}`}>
                                        {item.unionStatCd === 'A' ? '진행중' : '승인 대기'}
                                    </span>
                                </div>
                                <BandChips item={item} />
                                {item.bands.filter(b => b.apprStatCd === 'RQ').map(b => (
                                    <div key={b.cnNo} className="flex items-center justify-between text-[12px] text-gray-600">
                                        <span>{b.cnNm} 승인 대기 중</span>
                                        <button disabled={busy} onClick={() => cancelTarget(item, b.cnNo, b.cnNm)} className="h-8 px-3 rounded-lg border border-gray-200 bg-white font-bold disabled:opacity-50">요청 취소</button>
                                    </div>
                                ))}
                            </article>
                        ))}
                    </>
                )}
            </div>

            <CommonModal
                isOpen={!!confirm}
                type="confirm"
                message={confirm?.message}
                onConfirm={() => confirm?.onConfirm()}
                onCancel={() => setConfirm(null)}
            />
            <CommonModal isOpen={!!alertMessage} type="alert" message={alertMessage} onConfirm={() => setAlertMessage('')} />
        </div>
    );
};

export default UnionInboxPage;
