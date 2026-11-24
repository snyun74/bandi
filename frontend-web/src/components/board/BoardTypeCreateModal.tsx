import React, { useEffect, useState } from 'react';
import { FaTimes, FaInfoCircle } from 'react-icons/fa';

export interface CreatedBoardType {
    boardTypeNo: number;
    boardTypeNm: string;
}

interface BoardTypeCreateModalProps {
    isOpen: boolean;
    onClose: () => void;
    /** 개설 완료 시 호출 (생성된 게시판 정보) */
    onCreated: (boardType: CreatedBoardType) => void;
}

const NAME_MIN = 2;
const NAME_MAX = 50;
const DESC_MAX = 200;

type NameState = 'idle' | 'checking' | 'ok' | 'dup' | 'short';

/** 서버 오류 응답에서 메시지 추출 */
const readErrorMessage = async (res: Response, fallback: string) => {
    try {
        const data = await res.json();
        return data?.message || fallback;
    } catch {
        return fallback;
    }
};

/**
 * 게시판 만들기 바텀시트
 * - 이름(2~50자, 중복 확인), 설명(200자), 투표 기능 사용 여부
 */
const BoardTypeCreateModal: React.FC<BoardTypeCreateModalProps> = ({ isOpen, onClose, onCreated }) => {
    const [name, setName] = useState('');
    const [desc, setDesc] = useState('');
    const [voteUseYn, setVoteUseYn] = useState<'Y' | 'N'>('Y');
    const [nameState, setNameState] = useState<NameState>('idle');
    const [errorMessage, setErrorMessage] = useState('');
    const [saving, setSaving] = useState(false);

    // 열릴 때마다 입력값 초기화
    useEffect(() => {
        if (isOpen) {
            setName('');
            setDesc('');
            setVoteUseYn('Y');
            setNameState('idle');
            setErrorMessage('');
            setSaving(false);
        }
    }, [isOpen]);

    // 이름 입력 후 0.4초 뒤 중복 확인
    useEffect(() => {
        const trimmed = name.trim().replace(/\s+/g, ' ');
        if (!trimmed) {
            setNameState('idle');
            return;
        }
        if (trimmed.length < NAME_MIN) {
            setNameState('short');
            return;
        }
        setNameState('checking');
        const timer = window.setTimeout(async () => {
            try {
                const res = await fetch(`/api/board-types/check-name?name=${encodeURIComponent(trimmed)}`);
                if (res.ok) {
                    const data = await res.json();
                    setNameState(data.available ? 'ok' : 'dup');
                } else {
                    setNameState('idle');
                }
            } catch {
                setNameState('idle');
            }
        }, 400);
        return () => window.clearTimeout(timer);
    }, [name]);

    if (!isOpen) return null;

    const handleSubmit = async () => {
        const userId = localStorage.getItem('userId');
        if (!userId) {
            setErrorMessage('로그인이 필요한 서비스입니다.');
            return;
        }
        const trimmed = name.trim().replace(/\s+/g, ' ');
        if (trimmed.length < NAME_MIN || trimmed.length > NAME_MAX) {
            setErrorMessage(`게시판 이름은 ${NAME_MIN}~${NAME_MAX}자로 입력해 주세요.`);
            return;
        }
        if (nameState === 'dup') {
            setErrorMessage('같거나 비슷한 이름의 게시판이 이미 있습니다.');
            return;
        }
        if (desc.trim().length > DESC_MAX) {
            setErrorMessage(`게시판 설명은 ${DESC_MAX}자 이내로 입력해 주세요.`);
            return;
        }

        setSaving(true);
        setErrorMessage('');
        try {
            const res = await fetch('/api/board-types', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ userId, boardTypeNm: trimmed, boardTypeDesc: desc.trim(), voteUseYn }),
            });
            if (res.ok) {
                const created = await res.json();
                onCreated({ boardTypeNo: created.boardTypeNo, boardTypeNm: created.boardTypeNm });
            } else {
                if (res.status === 409) setNameState('dup');
                setErrorMessage(await readErrorMessage(res, '게시판을 만들지 못했습니다.'));
            }
        } catch (e) {
            console.error(e);
            setErrorMessage('서버와 통신 중 오류가 발생했습니다.');
        } finally {
            setSaving(false);
        }
    };

    const nameHint = {
        idle: { text: '', className: '' },
        checking: { text: '이름을 확인하는 중...', className: 'text-gray-400' },
        ok: { text: '사용할 수 있는 이름입니다', className: 'text-green-700' },
        dup: { text: '같거나 비슷한 이름의 게시판이 이미 있습니다', className: 'text-red-600' },
        short: { text: `${NAME_MIN}자 이상 입력해 주세요`, className: 'text-red-600' },
    }[nameState];

    const canSubmit = !saving && nameState !== 'dup' && nameState !== 'short' && name.trim().length >= NAME_MIN;

    return (
        <div className="fixed inset-0 z-[1000] flex items-end sm:items-center justify-center bg-black/50 backdrop-blur-sm" onClick={() => !saving && onClose()}>
            <div
                className="bg-white w-full sm:max-w-md rounded-t-3xl sm:rounded-3xl px-5 pt-2.5 pb-6 flex flex-col gap-5 max-h-[92vh] overflow-y-auto"
                style={{ fontFamily: '"Pretendard", sans-serif' }}
                onClick={e => e.stopPropagation()}
                role="dialog"
                aria-modal="true"
                aria-labelledby="board-type-create-title"
            >
                <span className="self-center w-10 h-1 rounded-full bg-gray-200 sm:hidden" />

                <div className="flex items-center justify-between">
                    <h2 id="board-type-create-title" className="text-[19px] font-extrabold text-[#0B1114]">게시판 만들기</h2>
                    <button onClick={onClose} disabled={saving} className="w-11 h-11 -mr-2.5 flex items-center justify-center text-gray-500 hover:text-gray-700" aria-label="닫기">
                        <FaTimes size={18} />
                    </button>
                </div>

                {/* 게시판 이름 */}
                <div className="flex flex-col gap-2">
                    <label htmlFor="bt-name" className="text-[13px] font-bold text-[#2F2F31]">
                        게시판 이름 <span className="text-red-600">*</span>
                    </label>
                    <input
                        id="bt-name"
                        type="text"
                        value={name}
                        maxLength={NAME_MAX}
                        onChange={e => setName(e.target.value)}
                        placeholder="예) 베이스 라인 연구소"
                        className={`h-12 rounded-xl px-3.5 text-[15px] border-[1.5px] focus:outline-none ${nameState === 'dup' || nameState === 'short' ? 'border-red-400' : 'border-gray-200 focus:border-[#00BDF8]'}`}
                    />
                    <div className="flex justify-between">
                        <span className={`text-[12px] ${nameHint.className}`}>{nameHint.text}</span>
                        <span className="text-[12px] text-gray-500">{name.length} / {NAME_MAX}</span>
                    </div>
                </div>

                {/* 게시판 설명 */}
                <div className="flex flex-col gap-2">
                    <label htmlFor="bt-desc" className="text-[13px] font-bold text-[#2F2F31]">게시판 설명</label>
                    <textarea
                        id="bt-desc"
                        rows={3}
                        value={desc}
                        maxLength={DESC_MAX}
                        onChange={e => setDesc(e.target.value)}
                        placeholder="어떤 이야기를 나누는 게시판인지 알려 주세요"
                        className="rounded-xl px-3.5 py-3 text-[14px] leading-[21px] border-[1.5px] border-gray-200 focus:border-[#00BDF8] focus:outline-none resize-none"
                    />
                    <span className="self-end text-[12px] text-gray-500">{desc.length} / {DESC_MAX}</span>
                </div>

                {/* 투표 기능 */}
                <div className="flex items-center justify-between gap-3 px-4 py-3.5 rounded-xl bg-[#F5F7F8]">
                    <div className="flex flex-col gap-0.5">
                        <span id="bt-vote-label" className="text-[14px] font-bold text-[#2F2F31]">투표 기능 사용</span>
                        <span className="text-[12px] text-gray-500">글 작성 시 투표를 첨부할 수 있어요</span>
                    </div>
                    <button
                        type="button"
                        role="switch"
                        aria-checked={voteUseYn === 'Y'}
                        aria-labelledby="bt-vote-label"
                        onClick={() => setVoteUseYn(prev => (prev === 'Y' ? 'N' : 'Y'))}
                        className={`relative shrink-0 w-[50px] h-[30px] rounded-full transition-colors ${voteUseYn === 'Y' ? 'bg-[#00BDF8]' : 'bg-gray-300'}`}
                    >
                        <span className={`absolute top-[3px] left-[3px] w-6 h-6 rounded-full bg-white shadow transition-transform ${voteUseYn === 'Y' ? 'translate-x-5' : ''}`} />
                    </button>
                </div>

                {/* 안내 */}
                <div className="flex gap-2 items-start text-[12px] leading-[19px] text-gray-600">
                    <FaInfoCircle className="shrink-0 mt-0.5 text-gray-400" size={13} />
                    <span>이름이 같거나 비슷한 게시판이 이미 있으면 만들 수 없어요. 운영정책에 맞지 않는 게시판은 관리자가 숨김 처리할 수 있습니다.</span>
                </div>

                {errorMessage && (
                    <p className="text-[13px] text-red-600 bg-red-50 rounded-lg px-3 py-2" role="alert">{errorMessage}</p>
                )}

                {/* 버튼 */}
                <div className="flex gap-2">
                    <button
                        onClick={onClose}
                        disabled={saving}
                        className="flex-1 h-[52px] rounded-[14px] bg-[#EEF2F4] text-gray-600 font-bold text-[15px] disabled:opacity-50"
                    >
                        취소
                    </button>
                    <button
                        onClick={handleSubmit}
                        disabled={!canSubmit}
                        className="flex-[2] h-[52px] rounded-[14px] bg-[#00BDF8] text-[#003C48] font-extrabold text-[15px] disabled:opacity-50"
                    >
                        {saving ? '만드는 중...' : '만들기'}
                    </button>
                </div>
            </div>
        </div>
    );
};

export default BoardTypeCreateModal;
