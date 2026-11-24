import React, { useCallback, useEffect, useState } from 'react';
import { FaPoll, FaCheckCircle } from 'react-icons/fa';
import CommonModal from '../common/CommonModal';

interface VoteItem {
    voteItemNo: number;
    itemSeq: number;
    itemNm: string;
    voteCnt: number | null;
    voterNickNms: string[] | null;
}

interface Vote {
    voteNo: number;
    voteTitle: string;
    multiSelYn: 'Y' | 'N';
    anonYn: 'Y' | 'N';
    voteEndDtime: string; // YYYYMMDDHHMMSS (KST)
    ended: boolean;
    participated: boolean;
    resultVisible: boolean;
    totalVoters: number;
    myItemNos: number[];
    items: VoteItem[];
}

interface BoardVoteBoxProps {
    boardNo: string | number;
}

/** YYYYMMDDHHMMSS (KST) → Date */
const parseKst = (dtime: string) =>
    new Date(`${dtime.slice(0, 4)}-${dtime.slice(4, 6)}-${dtime.slice(6, 8)}T${dtime.slice(8, 10)}:${dtime.slice(10, 12)}:${dtime.slice(12, 14) || '00'}+09:00`);

const formatEnd = (dtime: string) =>
    `${dtime.slice(0, 4)}.${dtime.slice(4, 6)}.${dtime.slice(6, 8)} ${dtime.slice(8, 10)}:${dtime.slice(10, 12)}`;

/** 남은 시간 문구 */
const remainingText = (dtime: string) => {
    const ms = parseKst(dtime).getTime() - Date.now();
    if (ms <= 0) return '종료';
    const minutes = Math.floor(ms / 60000);
    const days = Math.floor(minutes / 1440);
    const hours = Math.floor((minutes % 1440) / 60);
    if (days > 0) return `${days}일 ${hours}시간 남음`;
    if (hours > 0) return `${hours}시간 ${minutes % 60}분 남음`;
    return `${Math.max(1, minutes)}분 남음`;
};

const readErrorMessage = async (res: Response, fallback: string) => {
    try {
        const data = await res.json();
        return data?.message || fallback;
    } catch {
        return fallback;
    }
};

/**
 * 게시글 투표 영역
 * - 참여 전(진행중): 항목 선택 + 참여 인원·남은 시간만 표시
 * - 참여 후 또는 종료: 항목별 득표수·비율 공개 (공개 투표면 참여자 닉네임)
 * - 참여 후 변경·취소 불가
 */
const BoardVoteBox: React.FC<BoardVoteBoxProps> = ({ boardNo }) => {
    const userId = localStorage.getItem('userId') || '';
    const [vote, setVote] = useState<Vote | null>(null);
    const [selected, setSelected] = useState<number[]>([]);
    const [joining, setJoining] = useState(false);
    const [confirmOpen, setConfirmOpen] = useState(false);
    const [alertMessage, setAlertMessage] = useState('');

    const fetchVote = useCallback(async () => {
        try {
            const res = await fetch(`/api/boards/posts/${boardNo}/vote?userId=${encodeURIComponent(userId)}`);
            if (res.status === 200) {
                setVote(await res.json());
            } else {
                setVote(null);
            }
        } catch (e) {
            console.error('Failed to fetch vote', e);
        }
    }, [boardNo, userId]);

    useEffect(() => {
        fetchVote();
    }, [fetchVote]);

    if (!vote) return null;

    const isMulti = vote.multiSelYn === 'Y';
    const canVote = !vote.ended && !vote.participated;

    const toggleItem = (itemNo: number) => {
        if (!canVote) return;
        if (isMulti) {
            setSelected(prev => (prev.includes(itemNo) ? prev.filter(n => n !== itemNo) : [...prev, itemNo]));
        } else {
            setSelected([itemNo]);
        }
    };

    const handleVoteClick = () => {
        if (!userId) {
            setAlertMessage('로그인이 필요한 서비스입니다.');
            return;
        }
        if (selected.length === 0) {
            setAlertMessage('투표할 항목을 선택해 주세요.');
            return;
        }
        setConfirmOpen(true);
    };

    const submitVote = async () => {
        setConfirmOpen(false);
        setJoining(true);
        try {
            const res = await fetch(`/api/boards/posts/${boardNo}/vote/join`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ userId, voteItemNos: selected }),
            });
            if (res.ok) {
                setVote(await res.json());
                setSelected([]);
            } else {
                setAlertMessage(await readErrorMessage(res, '투표에 실패했습니다.'));
                fetchVote(); // 이미 참여했거나 종료된 경우 최신 상태로 갱신
            }
        } catch (e) {
            console.error(e);
            setAlertMessage('서버와 통신 중 오류가 발생했습니다.');
        } finally {
            setJoining(false);
        }
    };

    const maxCnt = vote.resultVisible ? Math.max(0, ...vote.items.map(i => i.voteCnt || 0)) : 0;

    return (
        <section className="mb-6 rounded-2xl border border-[#E3EAED] bg-[#F8FBFC] p-4" aria-label="투표">
            {/* 헤더 */}
            <div className="flex items-start gap-2 mb-1">
                <span className="shrink-0 mt-0.5 text-[#00A3D9]"><FaPoll size={16} aria-hidden="true" /></span>
                <h3 className="text-[15px] font-bold text-[#0B1114] leading-snug break-words">{vote.voteTitle}</h3>
            </div>
            <p className="text-[12px] text-gray-600 mb-3 pl-6">
                {isMulti ? '복수 선택' : '단일 선택'} · {vote.anonYn === 'Y' ? '익명 투표' : '공개 투표'}
                {' · '}
                <span className={vote.ended ? 'font-bold text-gray-600' : 'font-bold text-[#0B7FA8]'}>
                    {vote.ended ? '투표 종료' : remainingText(vote.voteEndDtime)}
                </span>
            </p>

            {/* 항목 */}
            {canVote ? (
                <fieldset className="space-y-2">
                    <legend className="sr-only">투표 항목 {isMulti ? '(복수 선택 가능)' : '(하나만 선택)'}</legend>
                    {vote.items.map(item => {
                        const checked = selected.includes(item.voteItemNo);
                        return (
                            <label
                                key={item.voteItemNo}
                                className={`flex items-center gap-3 min-h-[46px] px-3.5 py-2.5 rounded-xl border bg-white cursor-pointer transition-colors ${checked ? 'border-[#00BDF8] ring-1 ring-[#00BDF8]' : 'border-gray-200 hover:border-gray-300'}`}
                            >
                                <input
                                    type={isMulti ? 'checkbox' : 'radio'}
                                    name={`vote-${vote.voteNo}`}
                                    checked={checked}
                                    onChange={() => toggleItem(item.voteItemNo)}
                                    className="w-4 h-4 accent-[#00A3D9] shrink-0"
                                />
                                <span className="text-[14px] text-[#2F2F31] break-words">{item.itemNm}</span>
                            </label>
                        );
                    })}
                </fieldset>
            ) : (
                <ul className="space-y-2">
                    {vote.items.map(item => {
                        const cnt = item.voteCnt || 0;
                        const pct = vote.totalVoters > 0 ? Math.round((cnt / vote.totalVoters) * 100) : 0;
                        const mine = vote.myItemNos.includes(item.voteItemNo);
                        const leading = vote.resultVisible && cnt > 0 && cnt === maxCnt;
                        return (
                            <li key={item.voteItemNo} className="relative overflow-hidden rounded-xl border border-gray-200 bg-white">
                                {vote.resultVisible && (
                                    <span
                                        className={`absolute inset-y-0 left-0 ${leading ? 'bg-[#CDEFFB]' : 'bg-[#EEF2F4]'}`}
                                        style={{ width: `${pct}%` }}
                                        aria-hidden="true"
                                    />
                                )}
                                <div className="relative flex items-center gap-2 px-3.5 py-2.5 min-h-[46px]">
                                    {mine && <FaCheckCircle className="shrink-0 text-[#00A3D9]" size={14} aria-label="내가 선택한 항목" />}
                                    <span className={`flex-1 min-w-0 text-[14px] break-words ${leading ? 'font-bold text-[#0B1114]' : 'text-[#2F2F31]'}`}>
                                        {item.itemNm}
                                    </span>
                                    {vote.resultVisible && (
                                        <span className="shrink-0 text-[13px] font-bold text-[#2F2F31]">
                                            {pct}% <span className="font-medium text-gray-500">({cnt})</span>
                                        </span>
                                    )}
                                </div>
                                {vote.resultVisible && item.voterNickNms && item.voterNickNms.length > 0 && (
                                    <p className="relative px-3.5 pb-2 -mt-1 text-[11px] text-gray-500 truncate">
                                        {item.voterNickNms.slice(0, 5).join(', ')}
                                        {item.voterNickNms.length > 5 && ` 외 ${item.voterNickNms.length - 5}명`}
                                    </p>
                                )}
                            </li>
                        );
                    })}
                </ul>
            )}

            {/* 하단 */}
            <div className="flex items-center justify-between gap-3 mt-3">
                <span className="text-[12px] text-gray-600">
                    <b className="text-[#0B1114]">{vote.totalVoters}</b>명 참여 · 종료 {formatEnd(vote.voteEndDtime)}
                </span>
                {canVote && (
                    <button
                        onClick={handleVoteClick}
                        disabled={joining}
                        className="shrink-0 h-10 px-5 rounded-xl bg-[#00BDF8] hover:bg-[#00aadd] text-[#003C48] text-[14px] font-extrabold disabled:opacity-60"
                    >
                        {joining ? '투표 중...' : '투표하기'}
                    </button>
                )}
            </div>
            {canVote && (
                <p className="mt-2 text-[11px] text-gray-500">투표에 참여하면 항목별 결과를 볼 수 있어요. 투표 후에는 변경할 수 없습니다.</p>
            )}
            {!canVote && vote.participated && !vote.ended && (
                <p className="mt-2 text-[11px] text-gray-500">투표에 참여했습니다. 결과는 실시간으로 바뀔 수 있어요.</p>
            )}

            <CommonModal
                isOpen={confirmOpen}
                type="confirm"
                message={'투표 후에는 변경하거나 취소할 수 없습니다.\n투표하시겠습니까?'}
                onConfirm={submitVote}
                onCancel={() => setConfirmOpen(false)}
            />
            <CommonModal
                isOpen={!!alertMessage}
                type="alert"
                message={alertMessage}
                onConfirm={() => setAlertMessage('')}
            />
        </section>
    );
};

export default BoardVoteBox;
