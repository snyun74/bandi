import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { FaChevronLeft, FaChevronRight, FaSearch, FaPlus } from 'react-icons/fa';
import BoardTypeCreateModal from '../components/board/BoardTypeCreateModal';
import type { CreatedBoardType } from '../components/board/BoardTypeCreateModal';
import CommonModal from '../components/common/CommonModal';

interface BoardType {
    boardTypeNo: number;
    boardTypeNm: string;
    boardTypeDesc: string | null;
    popularRank: number | null;
}

type SortKey = 'POPULAR' | 'NEWEST' | 'MINE';

const SORTS: { key: SortKey; label: string }[] = [
    { key: 'POPULAR', label: '인기순' },
    { key: 'NEWEST', label: '최신 개설순' },
    { key: 'MINE', label: '내가 만든' },
];

/**
 * 게시판 목록 (메인 '더보기' / 커뮤니티 '전체 게시판')
 * - 기본: 최근 1개월 글 + 댓글 활동이 많은 순
 * - 게시판 이름·설명 검색, 게시판 만들기
 */
const BoardTypeList: React.FC = () => {
    const navigate = useNavigate();
    const userId = localStorage.getItem('userId') || '';

    const [boardTypes, setBoardTypes] = useState<BoardType[]>([]);
    const [loading, setLoading] = useState(false);
    const [keyword, setKeyword] = useState('');
    const [searchQuery, setSearchQuery] = useState('');
    const [sort, setSort] = useState<SortKey>('POPULAR');
    const [isCreateOpen, setIsCreateOpen] = useState(false);
    const [alertMessage, setAlertMessage] = useState('');

    useEffect(() => {
        let cancelled = false;
        (async () => {
            setLoading(true);
            try {
                const params = new URLSearchParams({ sort });
                if (searchQuery) params.append('keyword', searchQuery);
                if (userId) params.append('userId', userId);
                const res = await fetch(`/api/board-types?${params.toString()}`);
                if (res.ok && !cancelled) {
                    setBoardTypes(await res.json());
                }
            } catch (e) {
                console.error('Failed to fetch board types', e);
            } finally {
                if (!cancelled) setLoading(false);
            }
        })();
        return () => { cancelled = true; };
    }, [sort, searchQuery, userId]);

    const handleSearch = (e: React.FormEvent) => {
        e.preventDefault();
        setSearchQuery(keyword.trim());
    };

    const handleCreateClick = () => {
        if (!userId) {
            setAlertMessage('로그인이 필요한 서비스입니다.');
            return;
        }
        setIsCreateOpen(true);
    };

    const handleCreated = (created: CreatedBoardType) => {
        setIsCreateOpen(false);
        // 개설 후 바로 해당 게시판으로 이동
        navigate(`/main/board/type/${created.boardTypeNo}`);
    };

    const emptyMessage = searchQuery
        ? `'${searchQuery}'에 해당하는 게시판이 없습니다.`
        : sort === 'MINE' ? '아직 만든 게시판이 없습니다.' : '등록된 게시판이 없습니다.';

    return (
        <div className="flex flex-col min-h-screen bg-[#F5F7F8] font-['Pretendard'] text-gray-900 pb-28 relative">
            {/* Header */}
            <div className="bg-white sticky top-0 z-20 px-4 py-3.5 flex items-center gap-3">
                <button onClick={() => navigate(-1)} className="p-1 -ml-1 text-[#2F2F31] hover:text-[#00BDF8] transition-colors" aria-label="뒤로가기">
                    <FaChevronLeft size={18} />
                </button>
                <h1 className="text-[18px] font-bold text-[#0B1114]">게시판 목록</h1>
            </div>

            {/* 검색 + 정렬 */}
            <div className="bg-white px-4 pt-1 pb-3.5 border-b border-gray-100 space-y-3">
                <form onSubmit={handleSearch} className="relative max-w-lg mx-auto">
                    <label htmlFor="board-type-search" className="sr-only">게시판 검색</label>
                    <input
                        id="board-type-search"
                        type="search"
                        placeholder="게시판 이름, 설명으로 검색"
                        value={keyword}
                        onChange={e => setKeyword(e.target.value)}
                        className="w-full h-11 bg-[#F1F4F5] rounded-xl pl-10 pr-4 text-sm text-[#0B1114] placeholder-gray-400 focus:outline-none focus:ring-2 focus:ring-[#00BDF8]"
                    />
                    <FaSearch className="absolute left-3.5 top-1/2 -translate-y-1/2 text-gray-400" size={14} />
                </form>
                <div className="flex gap-1.5 max-w-lg mx-auto">
                    {SORTS.map(s => (
                        <button
                            key={s.key}
                            onClick={() => setSort(s.key)}
                            disabled={s.key === 'MINE' && !userId}
                            className={`h-8 px-3.5 rounded-full text-[12px] font-bold transition-colors disabled:opacity-40 ${sort === s.key
                                ? 'bg-[#003C48] text-white'
                                : 'bg-white border border-gray-200 text-gray-600 hover:bg-gray-50'}`}
                        >
                            {s.label}
                        </button>
                    ))}
                </div>
            </div>

            <div className="p-4 max-w-lg mx-auto w-full">
                <p className="text-[12px] text-gray-500 mb-2.5">
                    전체 <b className="text-[#0B1114]">{boardTypes.length}</b>개
                    {sort === 'POPULAR' && ' · 최근 1개월 활동이 많은 순'}
                </p>

                {loading ? (
                    <div className="py-10 text-center text-gray-400 text-xs flex items-center justify-center gap-2">
                        <div className="w-4 h-4 border-2 border-[#00BDF8] border-t-transparent rounded-full animate-spin" />
                        <span>게시판을 불러오는 중...</span>
                    </div>
                ) : boardTypes.length === 0 ? (
                    <div className="bg-white rounded-[12px] p-8 text-center border border-[#ECECEC]">
                        <p className="text-sm text-gray-500">{emptyMessage}</p>
                    </div>
                ) : (
                    <ul className="space-y-2">
                        {boardTypes.map(bt => {
                            const rank = sort === 'POPULAR' ? bt.popularRank : null;
                            return (
                                <li key={bt.boardTypeNo}>
                                    <button
                                        onClick={() => navigate(`/main/board/type/${bt.boardTypeNo}`)}
                                        className="w-full flex items-center gap-3 px-4 py-3.5 bg-white border border-[#ECECEC] rounded-[14px] text-left hover:border-gray-300 transition-colors"
                                    >
                                        {rank !== null && (
                                            <span className={`shrink-0 w-[26px] h-[26px] rounded-lg flex items-center justify-center text-[13px] font-extrabold ${rank <= 3 ? 'bg-[#00BDF8] text-white' : 'bg-[#EEF2F4] text-gray-600'}`}>
                                                {rank}
                                            </span>
                                        )}
                                        <span className="flex-1 min-w-0 flex flex-col gap-1">
                                            <span className="text-[15px] font-bold text-[#0B1114] truncate">{bt.boardTypeNm}</span>
                                            {bt.boardTypeDesc && (
                                                <span className="text-[12px] text-gray-500 truncate">{bt.boardTypeDesc}</span>
                                            )}
                                        </span>
                                        <FaChevronRight size={12} className="shrink-0 text-gray-300" />
                                    </button>
                                </li>
                            );
                        })}
                    </ul>
                )}
            </div>

            {/* 하단 고정: 게시판 만들기 */}
            <div className="fixed left-0 right-0 bottom-[calc(var(--nav-height,56px)+var(--safe-bottom,0px))] px-4 pt-3 pb-3 bg-gradient-to-t from-[#F5F7F8] via-[#F5F7F8] to-transparent z-30">
                <button
                    onClick={handleCreateClick}
                    className="max-w-lg mx-auto w-full h-[52px] rounded-[14px] bg-[#00BDF8] hover:bg-[#00aadd] text-[#003C48] font-extrabold text-[15px] flex items-center justify-center gap-1.5 shadow-sm"
                >
                    <FaPlus size={13} /> 게시판 만들기
                </button>
            </div>

            <BoardTypeCreateModal isOpen={isCreateOpen} onClose={() => setIsCreateOpen(false)} onCreated={handleCreated} />

            <CommonModal
                isOpen={!!alertMessage}
                type="alert"
                message={alertMessage}
                onConfirm={() => setAlertMessage('')}
            />
        </div>
    );
};

export default BoardTypeList;
