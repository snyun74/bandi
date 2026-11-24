import React, { useState, useRef, useEffect } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { FaChevronLeft, FaPaperclip } from 'react-icons/fa';
import CommonModal from '../components/common/CommonModal';
import SectionTitle from '../components/common/SectionTitle';
import { validateFileSize } from '../utils/fileUtils';

interface BoardTypeOption {
    boardTypeNo: number;
    boardTypeNm: string;
}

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

    // 작성 가능한 게시판 목록 (인기순)
    useEffect(() => {
        (async () => {
            try {
                const res = await fetch('/api/board-types?sort=POPULAR');
                if (res.ok) {
                    setBoardTypes(await res.json());
                }
            } catch (e) {
                console.error('Failed to fetch board types', e);
            }
        })();
    }, []);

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

        const formData = new FormData();
        // Construct the JSON object for the 'data' part
        const boardData = {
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
