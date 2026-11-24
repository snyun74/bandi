import React, { useState, useRef, useEffect } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { FaChevronLeft, FaPaperclip, FaPoll, FaPlus, FaTimes } from 'react-icons/fa';
import CommonModal from '../components/common/CommonModal';
import SectionTitle from '../components/common/SectionTitle';
import { validateFileSize } from '../utils/fileUtils';

interface BoardTypeOption {
    boardTypeNo: number;
    boardTypeNm: string;
    voteUseYn?: string;
}

const VOTE_ITEM_MIN = 2;
const VOTE_ITEM_MAX = 10;

/** Date → input[type=datetime-local] 값 (YYYY-MM-DDTHH:mm, 기기 현지 시각) */
const toLocalInput = (d: Date) => {
    const pad = (n: number) => String(n).padStart(2, '0');
    return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
};
const addHours = (h: number) => new Date(Date.now() + h * 60 * 60 * 1000);

/**
 * 게시글 작성 (/main/board/write?boardTypeNo=)
 * - 게시판에서 들어오면 해당 게시판이 선택되고, 메인/커뮤니티에서 들어오면 직접 선택
 */
const BoardWrite: React.FC = () => {
    const navigate = useNavigate();
    const [searchParams] = useSearchParams();
    const initialBoardTypeNo = searchParams.get('boardTypeNo') || '';

    const [boardTypes, setBoardTypes] = useState<BoardTypeOption[]>([]);
    const [boardTypeNo, setBoardTypeNo] = useState<string>(initialBoardTypeNo);

    // 투표 첨부 (투표 사용 게시판만)
    const [voteOn, setVoteOn] = useState(false);
    const [voteTitle, setVoteTitle] = useState('');
    const [voteItems, setVoteItems] = useState<string[]>(['', '']);
    const [voteMulti, setVoteMulti] = useState(false);
    const [voteAnon, setVoteAnon] = useState(true);
    const [voteEnd, setVoteEnd] = useState<string>(() => toLocalInput(addHours(24 * 7)));

    // 작성 가능한 게시판 목록
    // - 게시판에서 진입(boardTypeNo 지정): 해당 게시판을 찾기 위해 전체 목록
    // - 메인/커뮤니티에서 진입: 인기 게시판 TOP 5만 선택 가능 (그 외 게시판은 해당 게시판에 들어가 작성)
    useEffect(() => {
        (async () => {
            try {
                const url = initialBoardTypeNo ? '/api/board-types?sort=POPULAR' : '/api/board-types/top?size=5';
                const res = await fetch(url);
                if (res.ok) {
                    setBoardTypes(await res.json());
                }
            } catch (e) {
                console.error('Failed to fetch board types', e);
            }
        })();
    }, [initialBoardTypeNo]);

    const [title, setTitle] = useState("");
    const [content, setContent] = useState("");
    const [youtubeUrl, setYoutubeUrl] = useState("");
    const [file, setFile] = useState<File | null>(null);
    const [maskingYn, setMaskingYn] = useState("Y");

    // Modal state
    const [modal, setModal] = useState({
        isOpen: false,
        message: "",
        onConfirm: () => { }
    });

    const fileInputRef = useRef<HTMLInputElement>(null);

    const handleFileChange = (e: React.ChangeEvent<HTMLInputElement>) => {
        if (e.target.files && e.target.files.length > 0) {
            const selectedFile = e.target.files[0];

            // 파일 사이즈 체크
            const validation = validateFileSize(selectedFile);
            if (!validation.isValid) {
                setModal({
                    isOpen: true,
                    message: validation.message,
                    onConfirm: () => setModal(prev => ({ ...prev, isOpen: false }))
                });
                if (fileInputRef.current) fileInputRef.current.value = '';
                return;
            }

            setFile(selectedFile);
        }
    };

    const handleSubmit = async () => {
        if (!boardTypeNo) {
            setModal({
                isOpen: true,
                message: "게시판을 선택해 주세요.",
                onConfirm: () => setModal(prev => ({ ...prev, isOpen: false }))
            });
            return;
        }
        if (!title.trim() || !content.trim()) {
            setModal({
                isOpen: true,
                message: "제목과 내용을 모두 입력해주세요.",
                onConfirm: () => setModal(prev => ({ ...prev, isOpen: false }))
            });
            return;
        }

        const userId = localStorage.getItem('userId');
        if (!userId) {
            setModal({
                isOpen: true,
                message: "로그인이 필요한 서비스입니다.",
                onConfirm: () => setModal(prev => ({ ...prev, isOpen: false }))
            });
            return;
        }

        // 투표 입력값 검증 (서버에서도 동일하게 재검증)
        const useVote = voteEnabled && voteOn;
        if (useVote) {
            const items = voteItems.map(s => s.trim()).filter(Boolean);
            let voteError = '';
            if (!voteTitle.trim()) voteError = '투표 제목을 입력해 주세요.';
            else if (items.length < VOTE_ITEM_MIN) voteError = `투표 항목을 ${VOTE_ITEM_MIN}개 이상 입력해 주세요.`;
            else if (new Set(items.map(s => s.toLowerCase())).size !== items.length) voteError = '같은 투표 항목이 있습니다.';
            else if (!voteEnd) voteError = '투표 종료 일시를 입력해 주세요.';
            else if (new Date(voteEnd).getTime() < addHours(1).getTime() - 60 * 1000) voteError = '투표 종료 일시는 지금부터 1시간 이후로 설정해 주세요.';
            else if (new Date(voteEnd).getTime() > addHours(24 * 30).getTime()) voteError = '투표 기간은 최대 30일까지 설정할 수 있습니다.';
            if (voteError) {
                setModal({
                    isOpen: true,
                    message: voteError,
                    onConfirm: () => setModal(prev => ({ ...prev, isOpen: false }))
                });
                return;
            }
        }

        const formData = new FormData();
        // Construct the JSON object for the 'data' part
        const boardData = {
            vote: useVote ? {
                voteTitle: voteTitle.trim(),
                multiSelYn: voteMulti ? 'Y' : 'N',
                anonYn: voteAnon ? 'Y' : 'N',
                voteEndDtime: voteEnd.replace(/[^0-9]/g, ''), // YYYYMMDDHHmm
                items: voteItems.map(s => s.trim()).filter(Boolean),
            } : null,
            boardTypeNo: Number(boardTypeNo),
            title: title,
            content: content,
            userId: userId,
            youtubeUrl: youtubeUrl,
            maskingYn: maskingYn
        };

        // Append JSON data as a Blob with application/json type
        formData.append("data", new Blob([JSON.stringify(boardData)], { type: "application/json" }));

        if (file) {
            formData.append("file", file);
        }

        try {
            const response = await fetch(`/api/boards/posts`, {
                method: 'POST',
                body: formData,
            });

            if (response.ok) {
                setModal({
                    isOpen: true,
                    message: "게시글이 작성되었습니다.",
                    onConfirm: () => {
                        setModal(prev => ({ ...prev, isOpen: false }));
                        navigate(-1); // Go back to list
                    }
                });
            } else {
                let errorMessage = "게시글 작성에 실패했습니다.";
                try {
                    const data = await response.json();
                    if (data?.message) errorMessage = data.message;
                } catch {
                    // 메시지 없는 응답은 기본 문구 사용
                }
                setModal({
                    isOpen: true,
                    message: errorMessage,
                    onConfirm: () => setModal(prev => ({ ...prev, isOpen: false }))
                });
            }
        } catch (error) {
            console.error("Failed to create post", error);
            setModal({
                isOpen: true,
                message: "오류가 발생했습니다.",
                onConfirm: () => setModal(prev => ({ ...prev, isOpen: false }))
            });
        }
    };

    const selectedBoard = boardTypes.find(b => String(b.boardTypeNo) === boardTypeNo);
    const boardName = selectedBoard ? selectedBoard.boardTypeNm : "게시판";
    // 게시판에서 진입했고 목록에 있는 게시판이면 선택 고정 (메인/커뮤니티에서 진입 시 직접 선택)
    const isBoardFixed = !!initialBoardTypeNo && !!selectedBoard;
    const voteEnabled = selectedBoard?.voteUseYn === 'Y';

    const updateVoteItem = (idx: number, value: string) =>
        setVoteItems(prev => prev.map((v, i) => (i === idx ? value : v)));
    const addVoteItem = () =>
        setVoteItems(prev => (prev.length < VOTE_ITEM_MAX ? [...prev, ''] : prev));
    const removeVoteItem = (idx: number) =>
        setVoteItems(prev => (prev.length > VOTE_ITEM_MIN ? prev.filter((_, i) => i !== idx) : prev));

    return (
        <div className="flex flex-col h-full bg-white font-['Pretendard']" style={{ fontFamily: '"Pretendard", sans-serif' }}>
            {/* Header */}
            <div className="flex items-center px-4 py-4 mb-2">
                <button onClick={() => navigate(-1)} className="text-gray-600 mr-4">
                    <FaChevronLeft size={24} />
                </button>
                <h1 className="top-room-detail-title">{boardName} 글쓰기</h1>
            </div>

            <div className="flex-1 overflow-y-auto px-4 pb-20">
                {/* 게시판 선택 */}
                {!isBoardFixed && (
                    <div className="mb-4">
                        <SectionTitle className="!mt-0 mb-2">게시판</SectionTitle>
                        <label htmlFor="write-board-type" className="sr-only">게시판 선택</label>
                        <select
                            id="write-board-type"
                            value={boardTypeNo}
                            onChange={(e) => setBoardTypeNo(e.target.value)}
                            className="w-full bg-gray-50 border border-gray-200 rounded-xl px-4 py-3 text-sm focus:outline-none focus:ring-2 focus:ring-[#00BDF8]"
                        >
                            <option value="">게시판을 선택하세요</option>
                            {boardTypes.map(b => (
                                <option key={b.boardTypeNo} value={b.boardTypeNo}>{b.boardTypeNm}</option>
                            ))}
                        </select>
                        {!initialBoardTypeNo && (
                            <p className="mt-1.5 text-[11px] text-gray-500">
                                인기 게시판 TOP 5만 표시됩니다. 다른 게시판은{' '}
                                <button type="button" onClick={() => navigate('/main/board/types')} className="font-bold text-[#0B7FA8] underline">
                                    게시판 목록
                                </button>
                                에서 해당 게시판에 들어가 작성해 주세요.
                            </p>
                        )}
                    </div>
                )}

                {/* Title */}
                <div className="mb-4">
                    <SectionTitle className="!mt-0 mb-2">제목</SectionTitle>
                    <input
                        type="text"
                        className="w-full bg-gray-50 border border-gray-200 rounded-xl px-4 py-3 text-sm focus:outline-none focus:ring-2 focus:ring-[#00BDF8]"
                        value={title}
                        onChange={(e) => setTitle(e.target.value)}
                    />
                </div>

                {/* Content */}
                <div className="mb-4 flex-1">
                    <SectionTitle className="!mt-0 mb-2">내용</SectionTitle>
                    <textarea
                        className="w-full bg-gray-50 border border-gray-200 rounded-xl px-4 py-3 text-sm focus:outline-none focus:ring-2 focus:ring-[#00BDF8] min-h-[300px] resize-none"
                        value={content}
                        onChange={(e) => setContent(e.target.value)}
                    ></textarea>
                </div>

                {/* 투표 첨부 (투표 사용 게시판만) */}
                {voteEnabled && (
                    <div className="mb-4 rounded-2xl border border-gray-200 overflow-hidden">
                        <div className="flex items-center justify-between px-4 py-3 bg-gray-50">
                            <span id="vote-toggle-label" className="flex items-center gap-2 text-sm font-bold text-gray-700">
                                <FaPoll className="text-[#00A3D9]" aria-hidden="true" /> 투표 첨부
                            </span>
                            <button
                                type="button"
                                role="switch"
                                aria-checked={voteOn}
                                aria-labelledby="vote-toggle-label"
                                onClick={() => setVoteOn(prev => !prev)}
                                className={`relative shrink-0 w-[46px] h-[28px] rounded-full transition-colors ${voteOn ? 'bg-[#00BDF8]' : 'bg-gray-300'}`}
                            >
                                <span className={`absolute top-[3px] left-[3px] w-[22px] h-[22px] rounded-full bg-white shadow transition-transform ${voteOn ? 'translate-x-[18px]' : ''}`} />
                            </button>
                        </div>

                        {voteOn && (
                            <div className="px-4 py-4 space-y-4">
                                <div>
                                    <label htmlFor="vote-title" className="block text-[13px] font-bold text-gray-700 mb-1.5">투표 제목</label>
                                    <input
                                        id="vote-title"
                                        type="text"
                                        maxLength={200}
                                        value={voteTitle}
                                        onChange={(e) => setVoteTitle(e.target.value)}
                                        placeholder="무엇을 물어볼까요?"
                                        className="w-full bg-white border border-gray-200 rounded-xl px-4 py-3 text-sm focus:outline-none focus:ring-2 focus:ring-[#00BDF8]"
                                    />
                                </div>

                                <fieldset>
                                    <legend className="text-[13px] font-bold text-gray-700 mb-1.5">항목 ({VOTE_ITEM_MIN}~{VOTE_ITEM_MAX}개)</legend>
                                    <div className="space-y-2">
                                        {voteItems.map((item, idx) => (
                                            <div key={idx} className="flex items-center gap-2">
                                                <input
                                                    type="text"
                                                    maxLength={200}
                                                    value={item}
                                                    onChange={(e) => updateVoteItem(idx, e.target.value)}
                                                    placeholder={`항목 ${idx + 1}`}
                                                    aria-label={`투표 항목 ${idx + 1}`}
                                                    className="flex-1 min-w-0 bg-white border border-gray-200 rounded-xl px-4 py-2.5 text-sm focus:outline-none focus:ring-2 focus:ring-[#00BDF8]"
                                                />
                                                {voteItems.length > VOTE_ITEM_MIN && (
                                                    <button
                                                        type="button"
                                                        onClick={() => removeVoteItem(idx)}
                                                        className="shrink-0 w-10 h-10 flex items-center justify-center text-gray-400 hover:text-red-500"
                                                        aria-label={`항목 ${idx + 1} 삭제`}
                                                    >
                                                        <FaTimes size={14} />
                                                    </button>
                                                )}
                                            </div>
                                        ))}
                                    </div>
                                    {voteItems.length < VOTE_ITEM_MAX && (
                                        <button
                                            type="button"
                                            onClick={addVoteItem}
                                            className="mt-2 w-full h-10 rounded-xl border border-dashed border-gray-300 text-sm font-bold text-gray-600 hover:bg-gray-50 flex items-center justify-center gap-1.5"
                                        >
                                            <FaPlus size={11} /> 항목 추가
                                        </button>
                                    )}
                                </fieldset>

                                <div className="flex flex-wrap gap-x-5 gap-y-2">
                                    <label className="flex items-center gap-2 text-sm text-gray-700 cursor-pointer">
                                        <input type="checkbox" checked={voteMulti} onChange={(e) => setVoteMulti(e.target.checked)} className="w-4 h-4 accent-[#00A3D9]" />
                                        복수 선택 허용
                                    </label>
                                    <label className="flex items-center gap-2 text-sm text-gray-700 cursor-pointer">
                                        <input type="checkbox" checked={voteAnon} onChange={(e) => setVoteAnon(e.target.checked)} className="w-4 h-4 accent-[#00A3D9]" />
                                        익명 투표
                                    </label>
                                </div>

                                <div>
                                    <label htmlFor="vote-end" className="block text-[13px] font-bold text-gray-700 mb-1.5">종료 일시</label>
                                    <input
                                        id="vote-end"
                                        type="datetime-local"
                                        value={voteEnd}
                                        min={toLocalInput(addHours(1))}
                                        max={toLocalInput(addHours(24 * 30))}
                                        onChange={(e) => setVoteEnd(e.target.value)}
                                        className="w-full bg-white border border-gray-200 rounded-xl px-4 py-3 text-sm focus:outline-none focus:ring-2 focus:ring-[#00BDF8]"
                                    />
                                    <p className="mt-1.5 text-[11px] text-gray-500">1시간 후부터 최대 30일까지 설정할 수 있어요. 투표 후에는 변경할 수 없고, 글을 수정해도 투표는 바뀌지 않습니다.</p>
                                </div>
                            </div>
                        )}
                    </div>
                )}

                {/* Attachment & Link Area */}
                <div className="flex flex-col sm:flex-row gap-3 items-stretch sm:items-center mb-10">
                    {/* File Upload Button */}
                    <button
                        onClick={() => fileInputRef.current?.click()}
                        className="flex items-center justify-center gap-2 bg-gray-50 border border-gray-200 text-gray-600 px-4 py-3 rounded-xl text-sm transition-colors hover:bg-gray-100"
                    >
                        <FaPaperclip className="text-gray-400" />
                        <span className="truncate max-w-[150px] font-medium">{file ? file.name : "파일 업로드"}</span>
                    </button>
                    <input
                        type="file"
                        ref={fileInputRef}
                        onChange={handleFileChange}
                        className="hidden"
                    />

                    {/* YouTube Link Input */}
                    <div className="flex-1 relative">
                        <input
                            type="text"
                            placeholder="Youtube 링크를 입력하세요"
                            className="w-full bg-gray-50 border border-gray-200 rounded-xl px-4 py-3 text-sm focus:outline-none focus:ring-2 focus:ring-[#00BDF8] transition-all"
                            value={youtubeUrl}
                            onChange={(e) => setYoutubeUrl(e.target.value)}
                        />
                    </div>
                </div>

                {/* Anonymous Option */}
                <div className="mb-6 flex items-center gap-2 px-1">
                    <label className="flex items-center cursor-pointer group">
                        <div className="relative">
                            <input
                                type="checkbox"
                                className="sr-only"
                                checked={maskingYn === "Y"}
                                onChange={(e) => setMaskingYn(e.target.checked ? "Y" : "N")}
                            />
                            <div className={`w-5 h-5 border-2 rounded-md transition-all duration-200 flex items-center justify-center
                                ${maskingYn === "Y" ? 'bg-[#00BDF8] border-[#00BDF8]' : 'bg-white border-gray-300 group-hover:border-[#00BDF8]'}`}>
                                {maskingYn === "Y" && (
                                    <svg className="w-3.5 h-3.5 text-white" fill="none" viewBox="0 0 24 24" stroke="currentColor">
                                        <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="3" d="M5 13l4 4L19 7" />
                                    </svg>
                                )}
                            </div>
                        </div>
                        <span className="ml-2 text-sm text-gray-600 font-medium select-none">익명으로 작성</span>
                    </label>
                </div>

                {/* Submit Button */}
                <button
                    onClick={handleSubmit}
                    className="w-full bg-[#00BDF8] text-white py-4 rounded-xl font-bold text-[14px] shadow-md mb-6"
                >
                    게시글 생성
                </button>
            </div>

            <CommonModal
                isOpen={modal.isOpen}
                type="alert"
                message={modal.message}
                onConfirm={modal.onConfirm}
            />
        </div>
    );
};

export default BoardWrite;
