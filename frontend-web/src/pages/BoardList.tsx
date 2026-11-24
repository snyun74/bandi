import React, { useState, useEffect, useRef, useCallback } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { FaChevronLeft, FaPen, FaSearch, FaHeart, FaComment, FaTrashAlt, FaEye } from 'react-icons/fa';
import CommonModal from '../components/common/CommonModal';
import DefaultProfile from '../components/common/DefaultProfile';
import ProfileEditModal from '../components/profile/ProfileEditModal';

interface BoardPost {
    boardNo: number;
    boardTypeNo?: number;
    title: string;
    regDate: string;
    userNickNm: string;
    writerUserId?: string;
    likeCnt: number;
    commentCnt: number;
    viewCnt?: number;
    pinYn?: string;
    voteEndDtime?: string | null;
    isLiked: boolean;
    content?: string;
    profileImg?: string;
    profileImageUrl?: string;
    maskingYn?: string;
}

/** 게시판 유형 상세 (GET /api/board-types/{no}) */
interface BoardTypeInfo {
    boardTypeNo: number;
    boardTypeNm: string;
    boardTypeDesc: string | null;
    voteUseYn: string;
    ownerNickNm: string | null;
}

/**
 * 게시판별 게시글 목록 (/main/board/type/:boardTypeNo)
 * - 고정글(공지) 우선, 최신순, 제목 검색, 무한 스크롤
 */
const BoardList: React.FC = () => {
    const navigate = useNavigate();
    const { boardTypeNo } = useParams<{ boardTypeNo: string }>();
    const [boardInfo, setBoardInfo] = useState<BoardTypeInfo | null>(null);
    const [boardNotFound, setBoardNotFound] = useState(false);
    const [posts, setPosts] = useState<BoardPost[]>([]);
    const [page, setPage] = useState(0);
    const [hasMore, setHasMore] = useState(true);
    const [loading, setLoading] = useState(false);
    const [keyword, setKeyword] = useState("");
    const [searchQuery, setSearchQuery] = useState("");
    const userId = localStorage.getItem("userId");

    const [isModalOpen, setIsModalOpen] = useState(false);
    const [modalMessage, setModalMessage] = useState("");
    const [onModalConfirm, setOnModalConfirm] = useState<(() => void) | null>(null);

    const [isDeleteConfirmOpen, setIsDeleteConfirmOpen] = useState(false);
    const [postToDelete, setPostToDelete] = useState<number | null>(null);

    // Profile Modal State
    const [selectedUserId, setSelectedUserId] = useState<string | null>(null);
    const [isProfileModalOpen, setIsProfileModalOpen] = useState(false);

    const observer = useRef<IntersectionObserver | null>(null);
    const lastPostRef = useRef<HTMLDivElement | null>(null);

    const boardName = boardInfo?.boardTypeNm || (boardNotFound ? '게시판' : '');

    // 한국 시간 기준 현재 일시 (YYYYMMDDHHMMSS) - 투표 진행/종료 표시용
    const nowKst = new Intl.DateTimeFormat('sv-SE', {
        timeZone: 'Asia/Seoul', year: 'numeric', month: '2-digit', day: '2-digit',
        hour: '2-digit', minute: '2-digit', second: '2-digit', hour12: false,
    }).format(new Date()).replace(/[^0-9]/g, '');

    // 게시판 정보 조회
    useEffect(() => {
        if (!boardTypeNo) return;
        let cancelled = false;
        setBoardInfo(null);
        setBoardNotFound(false);
        (async () => {
            try {
                const res = await fetch(`/api/board-types/${boardTypeNo}`);
                if (cancelled) return;
                if (res.ok) {
                    setBoardInfo(await res.json());
                } else {
                    setBoardNotFound(true);
                }
            } catch (e) {
                console.error('Failed to fetch board type', e);
            }
        })();
        return () => { cancelled = true; };
    }, [boardTypeNo]);

    // Reset list when board type or search query changes
    useEffect(() => {
        setPosts([]);
        setPage(0);
        setHasMore(true);
        fetchPosts(0, true);
    }, [boardTypeNo, searchQuery]);

    const fetchPosts = async (pageNum: number, isReset: boolean = false) => {
        if (!boardTypeNo) return;
        setLoading(true);
        try {
            const currentUserId = localStorage.getItem("userId") || "";
            const params = new URLSearchParams();
            params.append('boardTypeNo', boardTypeNo);
            params.append('userId', currentUserId);
            params.append('page', pageNum.toString());
            params.append('size', '30');
            if (searchQuery) params.append('keyword', searchQuery);

            const response = await fetch(`/api/boards?${params.toString()}`);
            if (response.ok) {
                const data = await response.json();
                const newPosts = data.content || [];

                setPosts(prev => isReset ? newPosts : [...prev, ...newPosts]);
                setHasMore(!data.last && newPosts.length === 30);
            } else {
                setHasMore(false);
            }
        } catch (error) {
            console.error("Failed to fetch posts", error);
            setHasMore(false);
        } finally {
            setLoading(false);
        }
    };

    const handleObserver = useCallback((entries: IntersectionObserverEntry[]) => {
        const target = entries[0];
        if (target.isIntersecting && hasMore && !loading) {
            setPage(prev => {
                const nextPage = prev + 1;
                fetchPosts(nextPage);
                return nextPage;
            });
        }
    }, [hasMore, loading]);

    useEffect(() => {
        const option = {
            root: null,
            rootMargin: "20px",
            threshold: 0
        };
        observer.current = new IntersectionObserver(handleObserver, option);
        if (lastPostRef.current) observer.current.observe(lastPostRef.current);

        return () => {
            if (observer.current) observer.current.disconnect();
        };
    }, [handleObserver]);

    const handleSearch = (e: React.FormEvent) => {
        e.preventDefault();
        setSearchQuery(keyword);
    };

    const confirmDeletePost = (e: React.MouseEvent, boardNo: number) => {
        e.stopPropagation();
        setPostToDelete(boardNo);
        setIsDeleteConfirmOpen(true);
    };

    const handleDeletePost = async () => {
        if (!userId || !postToDelete) {
            setModalMessage('필수 정보가 누락되었습니다.');
            setOnModalConfirm(null);
            setIsModalOpen(true);
            return;
        }
        try {
            const res = await fetch(`/api/boards/posts/${postToDelete}?userId=${userId}`, {
                method: 'DELETE'
            });

            if (res.ok) {
                setIsDeleteConfirmOpen(false);
                setPostToDelete(null);
                setModalMessage('게시글이 삭제되었습니다.');
                setOnModalConfirm(() => () => {
                    setPosts([]);
                    setPage(0);
                    setHasMore(true);
                    fetchPosts(0, true);
                });
                setIsModalOpen(true);
            } else {
                setIsDeleteConfirmOpen(false);
                setPostToDelete(null);
                setModalMessage('삭제에 실패했습니다.');
                setOnModalConfirm(null);
                setIsModalOpen(true);
            }
        } catch (e) {
            console.error('Failed to delete post', e);
            setIsDeleteConfirmOpen(false);
            setPostToDelete(null);
            setModalMessage('오류가 발생했습니다.');
            setOnModalConfirm(null);
            setIsModalOpen(true);
        }
    };

    const formatShortDate = (dateStr: string) => {
        if (!dateStr || dateStr.length < 8) return dateStr || '';
        const y = dateStr.substring(2, 4);
        const m = dateStr.substring(4, 6);
        const d = dateStr.substring(6, 8);
        return `${y}.${m}.${d}`;
    };

    const handleWriteClick = () => {
        if (!userId) {
            alert("로그인이 필요한 서비스입니다.");
            return;
        }
        navigate(`/main/board/write?boardTypeNo=${boardTypeNo}`);
    };

    if (boardNotFound) {
        return (
            <div className="flex flex-col min-h-screen bg-[#F7F9FC] font-['Pretendard'] items-center justify-center gap-3 p-6 text-center">
                <p className="text-sm text-gray-600">게시판을 찾을 수 없습니다.</p>
                <button onClick={() => navigate('/main/board/types')} className="text-sm font-bold text-[#0B7FA8] underline">게시판 목록으로</button>
            </div>
        );
    }

    return (
        <div className="flex flex-col min-h-screen bg-[#F7F9FC] font-['Pretendard'] text-gray-900 pb-20 relative">
            {/* Header */}
            <div className="bg-white border-b border-gray-100 sticky top-0 z-20 px-4 py-3.5 flex items-center justify-between shadow-xs">
                <div className="flex items-center gap-3">
                    <button
                        onClick={() => navigate(-1)}
                        className="p-1 -ml-1 text-[#2F2F31] hover:text-[#00BDF8] transition-colors"
                        aria-label="뒤로가기"
                    >
                        <FaChevronLeft size={18} />
                    </button>
                    <h1 className="text-[18px] font-bold text-[#0B1114] truncate">{boardName}</h1>
                </div>
                <button
                    onClick={handleWriteClick}
                    className="p-1.5 text-[#00BDF8] hover:text-[#00a8e0] active:scale-95 transition-all"
                    title="글쓰기"
                    aria-label="글쓰기"
                >
                    <FaPen size={18} />
                </button>
            </div>

            {/* 게시판 소개 */}
            {boardInfo && (boardInfo.boardTypeDesc || boardInfo.voteUseYn === 'Y' || boardInfo.ownerNickNm) && (
                <div className="bg-white px-5 pt-3 pb-4 border-b border-[#ECECEC] space-y-2">
                    {boardInfo.boardTypeDesc && (
                        <p className="text-[13px] leading-5 text-gray-600 whitespace-pre-wrap max-w-lg mx-auto">{boardInfo.boardTypeDesc}</p>
                    )}
                    <div className="flex items-center gap-1.5 max-w-lg mx-auto">
                        {boardInfo.voteUseYn === 'Y' && (
                            <span className="text-[11px] font-bold text-[#8A4B00] bg-[#FFF1DB] rounded px-1.5 py-0.5">투표 사용</span>
                        )}
                        {boardInfo.ownerNickNm && (
                            <span className="text-[11px] text-gray-500">개설 {boardInfo.ownerNickNm}</span>
                        )}
                    </div>
                </div>
            )}

            <div className="p-4 space-y-4 max-w-lg mx-auto w-full">
                {/* Search */}
                <div>
                    <form onSubmit={handleSearch} className="relative">
                        <input
                            type="text"
                            placeholder="이 게시판에서 제목 검색"
                            aria-label="이 게시판에서 제목 검색"
                            className="w-full bg-white border border-[#ECECEC] rounded-full py-2.5 pl-10 pr-4 text-sm text-[#2F2F31] placeholder-gray-400 focus:outline-none focus:border-[#00BDF8] shadow-[0px_2px_6px_rgba(0,0,0,0.02)] transition-all"
                            value={keyword}
                            onChange={(e) => setKeyword(e.target.value)}
                        />
                        <FaSearch className="absolute left-3.5 top-1/2 -translate-y-1/2 text-gray-400" size={14} />
                    </form>
                </div>

                {/* List */}
                <div className="space-y-3">
                    {posts.length > 0 ? (
                        posts.map((post) => {
                            const isAnonymous = post.maskingYn === 'Y' || (!post.userNickNm && !post.maskingYn);
                            const displayName = isAnonymous ? '익명' : (post.userNickNm || '익명');
                            const profileImgUrl = isAnonymous ? null : (post.profileImg || post.profileImageUrl);

                            return (
                                <div
                                    key={post.boardNo}
                                    onClick={() => navigate(`/main/board/detail/${post.boardNo}`)}
                                    className="bg-white rounded-[12px] p-[16px_20px] border border-[#ECECEC] shadow-[0px_2px_8px_rgba(0,0,0,0.03)] cursor-pointer hover:border-gray-300 hover:shadow-md transition-all space-y-3"
                                >
                                    {/* 상단: 고정글 뱃지 + 제목 + 작성일 */}
                                    <div className="flex items-center justify-between gap-2">
                                        <div className="flex items-center gap-2 min-w-0 flex-1">
                                            {post.pinYn === 'Y' && (
                                                <span className="text-[11px] font-bold text-white bg-[#003C48] rounded px-1.5 py-0.5 shrink-0">
                                                    공지
                                                </span>
                                            )}
                                            {post.voteEndDtime && (
                                                <span className={`text-[11px] font-bold rounded px-1.5 py-0.5 shrink-0 ${post.voteEndDtime > nowKst ? 'text-[#8A4B00] bg-[#FFF1DB]' : 'text-gray-600 bg-gray-100'}`}>
                                                    {post.voteEndDtime > nowKst ? '투표 진행중' : '투표 종료'}
                                                </span>
                                            )}
                                            <h4 className="text-[14px] font-semibold leading-[18px] text-[#2F2F31] truncate">
                                                {post.title}
                                            </h4>
                                        </div>
                                        <span className="text-[10px] font-semibold leading-[14px] text-[#737373] shrink-0">
                                            {formatShortDate(post.regDate)}
                                        </span>
                                    </div>

                                    {/* 본문 미리보기 */}
                                    {post.content && (
                                        <p className="text-[14px] font-medium leading-[22px] text-[#55575B] line-clamp-2 whitespace-pre-wrap">
                                            {post.content}
                                        </p>
                                    )}

                                    {/* 하단: 작성자 프로필 + 좋아요/댓글 수 + 삭제 */}
                                    <div className="flex items-center justify-between pt-1">
                                        <div 
                                            className={`flex items-center gap-1.5 min-w-0 ${!isAnonymous && post.writerUserId ? 'cursor-pointer group' : ''}`}
                                            onClick={(e) => {
                                                if (!isAnonymous && post.writerUserId) {
                                                    e.stopPropagation();
                                                    setSelectedUserId(post.writerUserId);
                                                    setIsProfileModalOpen(true);
                                                }
                                            }}
                                        >
                                            <div 
                                                className={`w-[26px] h-[26px] rounded-full overflow-hidden shrink-0 border border-gray-200 flex items-center justify-center bg-gray-100 ${!isAnonymous && post.writerUserId ? 'group-hover:ring-2 group-hover:ring-[#00BDF8] group-hover:scale-105 active:scale-95 transition-all shadow-xs' : ''}`}
                                                title={!isAnonymous && post.writerUserId ? "프로필 보기" : undefined}
                                            >
                                                {profileImgUrl ? (
                                                    <img
                                                        src={profileImgUrl}
                                                        alt={displayName}
                                                        className="w-full h-full object-cover"
                                                        onError={(e) => {
                                                            (e.target as HTMLElement).style.display = 'none';
                                                        }}
                                                    />
                                                ) : (
                                                    <DefaultProfile type="user" iconSize={12} className="w-full h-full" />
                                                )}
                                            </div>
                                            <span className={`text-[14px] font-semibold leading-[18px] text-[#2F2F31] truncate ${!isAnonymous && post.writerUserId ? 'group-hover:underline group-hover:text-[#00BDF8]' : ''}`}>
                                                {displayName}
                                            </span>
                                        </div>

                                        <div className="flex items-center gap-3 shrink-0">
                                            <span className="flex items-center gap-1 text-[12px] font-bold text-red-500">
                                                <FaHeart size={11} className="text-red-500" />
                                                {post.likeCnt || 0}
                                            </span>
                                            <span className="flex items-center gap-1 text-[12px] font-bold text-[#8E9196]">
                                                <FaComment size={11} className="text-[#D9D9DB]" />
                                                {post.commentCnt || 0}
                                            </span>
                                            <span className="flex items-center gap-1 text-[12px] font-semibold text-[#8E9196]" title="조회수">
                                                <FaEye size={12} className="text-[#C4C7CB]" />
                                                {post.viewCnt || 0}
                                            </span>
                                            {post.writerUserId === userId && (
                                                <button
                                                    onClick={(e) => confirmDeletePost(e, post.boardNo)}
                                                    className="flex items-center gap-1 text-[11px] text-gray-400 hover:text-red-500 font-medium pl-1 transition-colors"
                                                    title="게시글 삭제"
                                                >
                                                    <FaTrashAlt size={10} />
                                                    <span>삭제</span>
                                                </button>
                                            )}
                                        </div>
                                    </div>
                                </div>
                            );
                        })
                    ) : (
                        !loading && (
                            <div className="bg-white rounded-[12px] p-8 text-center text-gray-400 text-xs border border-[#ECECEC]">
                                <p className="text-sm text-gray-500 mb-1">등록된 게시글이 없습니다.</p>
                                <p className="text-xs text-gray-400">첫 번째 이야기를 남겨보세요!</p>
                            </div>
                        )
                    )}

                    {/* 무한스크롤 감지 div */}
                    <div ref={lastPostRef} className="py-2 text-center">
                        {loading && (
                            <div className="py-4 text-center text-gray-400 text-xs flex items-center justify-center gap-2">
                                <div className="w-4 h-4 border-2 border-[#00BDF8] border-t-transparent rounded-full animate-spin" />
                                <span>게시글을 불러오는 중...</span>
                            </div>
                        )}
                    </div>
                </div>
            </div>

            {/* 우하단 플로팅 글쓰기 FAB 버튼 */}
            <button
                onClick={handleWriteClick}
                className="fixed bottom-[calc(var(--nav-height,56px)+var(--safe-bottom,0px)+18px)] right-4 md:right-[max(1.25rem,calc((100vw-480px)/2+1.25rem))] w-[48px] h-[48px] rounded-full bg-[#00BDF8] hover:bg-[#00a8e0] active:scale-95 text-white shadow-lg flex items-center justify-center transition-all z-40"
                aria-label="글쓰기"
            >
                <FaPen size={17} />
            </button>

            {/* Alert Modal */}
            <CommonModal
                isOpen={isModalOpen}
                type="alert"
                message={modalMessage}
                onConfirm={() => {
                    setIsModalOpen(false);
                    if (onModalConfirm) {
                        onModalConfirm();
                        setOnModalConfirm(null);
                    }
                }}
            />

            {/* Delete Confirm Modal */}
            <CommonModal
                isOpen={isDeleteConfirmOpen}
                type="confirm"
                message="게시글을 삭제하시겠습니까?"
                onConfirm={handleDeletePost}
                onCancel={() => {
                    setIsDeleteConfirmOpen(false);
                    setPostToDelete(null);
                }}
            />

            {/* User Profile Modal */}
            {selectedUserId && (
                <ProfileEditModal
                    isOpen={isProfileModalOpen}
                    onClose={() => {
                        setIsProfileModalOpen(false);
                        setSelectedUserId(null);
                    }}
                    userId={selectedUserId}
                    onProfileUpdate={() => {}}
                    isReadOnly={selectedUserId !== localStorage.getItem('userId')}
                />
            )}
        </div>
    );
};

export default BoardList;
