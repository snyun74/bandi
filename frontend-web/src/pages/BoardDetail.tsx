import React, { useState, useEffect, useRef } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { FaChevronLeft, FaHeart, FaRegHeart, FaRegCommentDots, FaRegBookmark, FaBookmark, FaEdit, FaPaperclip, FaImage, FaTimes, FaBan, FaExclamationTriangle } from 'react-icons/fa';
import CommonModal from '../components/common/CommonModal';
import SectionTitle from '../components/common/SectionTitle';
import ProfileEditModal from '../components/profile/ProfileEditModal';
import BoardVoteBox from '../components/board/BoardVoteBox';
import { validateFileSize } from '../utils/fileUtils';

const UserAvatar: React.FC<{ userId: string; size?: string; isAnonymous?: boolean; onClick?: () => void }> = ({ userId, size = 'w-8 h-8', isAnonymous = false, onClick }) => {
    const [img, setImg] = React.useState<string | null | undefined>(undefined);
    React.useEffect(() => {
        if (isAnonymous) {
            setImg(null);
            return;
        }
        fetch(`/api/user/profile/${userId}`)
            .then(r => r.ok ? r.json() : null)
            .then(d => setImg(d?.profileImageUrl || null))
            .catch(() => setImg(null));
    }, [userId, isAnonymous]);
    if (img === undefined) return <div className={`${size} bg-gray-200 rounded-full flex-shrink-0`} />;
    if (img) {
        return (
            <img 
                src={img} 
                alt="" 
                className={`${size} rounded-full flex-shrink-0 object-cover ${onClick && !isAnonymous ? 'cursor-pointer hover:ring-2 hover:ring-[#00BDF8] hover:scale-105 active:scale-95 transition-all shadow-xs' : ''}`} 
                onClick={!isAnonymous ? onClick : undefined}
                title={!isAnonymous && onClick ? "프로필 보기" : undefined}
            />
        );
    }
    return (
        <div 
            className={`${size} bg-gray-100 rounded-full flex-shrink-0 overflow-hidden border border-gray-100 ${onClick && !isAnonymous ? 'cursor-pointer hover:ring-2 hover:ring-[#00BDF8] hover:scale-105 active:scale-95 transition-all shadow-xs' : ''}`}
            onClick={!isAnonymous ? onClick : undefined}
            title={!isAnonymous && onClick ? "프로필 보기" : undefined}
        >
            <img src="/images/default_profile.png" alt="" className="w-full h-full object-cover opacity-60" />
        </div>
    );
};

interface Comment {
    replyNo: number;
    boardNo: number;
    content: string;
    replyUserId: string;
    userNickNm: string;
    regDate: string;
    likeCnt?: number;
    isLiked?: boolean;
    parentReplyNo?: number | null;
    depth?: number;
    childReplyCount?: number;
    maskingYn?: string;
}

interface PostDetail {
    boardNo: number;
    boardTypeFg?: string;
    boardTypeNo?: number;
    boardTypeNm?: string;
    viewCnt?: number;
    title: string;
    content: string;
    writerUserId: string;
    userNickNm: string;
    regDate: string;
    likeCnt: number;
    isLiked: boolean;
    scrapCnt: number;
    isScrapped: boolean;
    youtubeUrl?: string; // Optional
    attachFilePath?: string; // Optional
    maskingYn?: string;
}

const BoardDetail: React.FC = () => {
    const navigate = useNavigate();
    const { boardNo } = useParams<{ boardNo: string }>();
    const [post, setPost] = useState<PostDetail | null>(null);
    const [comments, setComments] = useState<Comment[]>([]);
    const [replyingTo, setReplyingTo] = useState<number | null>(null);
    const [replyInput, setReplyInput] = useState("");
    const [commentInput, setCommentInput] = useState("");
    const [isAnonymous, setIsAnonymous] = useState(false);
    const [isReplyAnonymous, setIsReplyAnonymous] = useState(false);

    // Scrap Modal State
    const [isModalOpen, setIsModalOpen] = useState(false);
    const [modalMessage, setModalMessage] = useState("");

    const [isEditModalOpen, setIsEditModalOpen] = useState(false);
    const [editTitle, setEditTitle] = useState("");
    const [editContent, setEditContent] = useState("");
    const [editYoutubeUrl, setEditYoutubeUrl] = useState("");
    const [editFile, setEditFile] = useState<File | null>(null);
    const [editFilePreview, setEditFilePreview] = useState<string | null>(null);
    const editFileInputRef = useRef<HTMLInputElement>(null);

    const userId = localStorage.getItem('userId');
    const commentTextareaRef = useRef<HTMLTextAreaElement>(null);
    const replyTextareaRef = useRef<HTMLTextAreaElement>(null);

    // Profile Modal State
    const [selectedUserId, setSelectedUserId] = useState<string | null>(null);
    const [isProfileModalOpen, setIsProfileModalOpen] = useState(false);

    // Delete Modal State
    const [deleteModal, setDeleteModal] = useState<{
        isOpen: boolean;
        type: 'confirm' | 'alert';
        message: string;
        onConfirm: () => void;
    }>({
        isOpen: false,
        type: 'confirm',
        message: "",
        onConfirm: () => { }
    });

    // Report & Block State
    const [isBlockConfirmOpen, setIsBlockConfirmOpen] = useState(false);
    const [isReportConfirmOpen, setIsReportConfirmOpen] = useState(false);
    const [isReportInputOpen, setIsReportInputOpen] = useState(false);
    const [reportContent, setReportContent] = useState("");

    useEffect(() => {
        if (boardNo) {
            fetchPostDetail();
            fetchComments();
        }
    }, [boardNo]);

    // 조회수 증가: 게시글 진입 시 1회만 (좋아요·스크랩 후 상세 재조회 시에는 증가하지 않음)
    useEffect(() => {
        if (!boardNo) return;
        fetch(`/api/boards/posts/${boardNo}/view`, { method: 'POST' }).catch(() => { /* 조회수 실패는 무시 */ });
    }, [boardNo]);

    const fetchPostDetail = async () => {
        try {
            const safeUserId = userId || "";
            const res = await fetch(`/api/boards/posts/${boardNo}?userId=${safeUserId}`);
            if (res.ok) {
                const data = await res.json();
                setPost(data);
            } else {
                console.error("Fetch failed");
                alert("게시글을 불러오지 못했습니다.");
                navigate(-1);
            }
        } catch (e) {
            console.error("Failed to fetch post", e);
            alert("오류가 발생했습니다.");
            navigate(-1);
        }
    };

    const fetchComments = async () => {
        try {
            const safeUserId = userId || "";
            const res = await fetch(`/api/boards/posts/${boardNo}/comments?userId=${safeUserId}&_=${new Date().getTime()}`);
            if (res.ok) {
                const data = await res.json();
                setComments(Array.isArray(data) ? data : []);
            } else {
                console.error(`Failed to fetch comments. Status: ${res.status}`);
            }
        } catch (e) {
            console.error("Failed to fetch comments", e);
        }
    };

    // 익명 작성자 번호 매핑: 글쓴이는 '익명(글쓴이)', 다른 익명 작성자는 댓글 작성 순서대로 '익명1', '익명2', ...
    const anonymousMap = React.useMemo(() => {
        const map = new Map<string, string>();
        let counter = 1;
        comments.forEach(comment => {
            if (comment.maskingYn === 'Y' && comment.replyUserId) {
                if (comment.replyUserId === post?.writerUserId) {
                    if (!map.has(comment.replyUserId)) {
                        map.set(comment.replyUserId, '익명(글쓴이)');
                    }
                } else {
                    if (!map.has(comment.replyUserId)) {
                        map.set(comment.replyUserId, `익명${counter}`);
                        counter++;
                    }
                }
            }
        });
        return map;
    }, [comments, post?.writerUserId]);

    const getCommentAuthorDisplay = (comment: Comment) => {
        const isPostAuthor = comment.replyUserId === post?.writerUserId;
        if (comment.maskingYn === 'Y') {
            return anonymousMap.get(comment.replyUserId) || (isPostAuthor ? '익명(글쓴이)' : '익명');
        }
        const baseNick = comment.userNickNm || comment.replyUserId || "사용자";
        return isPostAuthor ? `${baseNick}(글쓴이)` : baseNick;
    };

    const handleReplyClick = (comment: Comment) => {
        if (comment.parentReplyNo) {
            alert("답글에는 답글을 달 수 없습니다.");
            return;
        }
        if (replyingTo === comment.replyNo) {
            setReplyingTo(null);
            setReplyInput("");
        } else {
            setReplyingTo(comment.replyNo);
            setReplyInput("");
        }
    };

    const handleSubmitReply = async (parentReplyNo: number) => {
        if (!replyInput.trim() || !userId || !boardNo) return;

        try {
            const res = await fetch(`/api/boards/posts/${boardNo}/comments`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ userId, content: replyInput, parentReplyNo, maskingYn: isReplyAnonymous ? 'Y' : 'N' })
            });

            if (res.ok) {
                setReplyingTo(null);
                setReplyInput("");
                setIsReplyAnonymous(false);
                fetchComments();
                // fetchPostDetail(); 
            }
        } catch (e) {
            console.error("Failed to submit reply", e);
        }
    };

    const handleSubmitComment = async () => {
        if (!commentInput.trim() || !userId || !boardNo) return;

        try {
            const res = await fetch(`/api/boards/posts/${boardNo}/comments`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ userId, content: commentInput, maskingYn: isAnonymous ? 'Y' : 'N' })
            });

            if (res.ok) {
                setCommentInput("");
                setIsAnonymous(false);
                fetchComments();
                // fetchPostDetail(); 
            }
        } catch (e) {
            console.error("Failed to submit comment", e);
        }
    };

    const handleLike = async () => {
        if (!userId || !boardNo) {
            alert("로그인이 필요합니다.");
            return;
        }
        try {
            const res = await fetch(`/api/boards/posts/${boardNo}/like`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ userId })
            });

            if (res.ok) {
                fetchPostDetail(); // Refresh to get updated count
            }
        } catch (e) {
            console.error("Failed to like post", e);
        }
    };

    const handleScrap = async () => {
        if (!userId || !boardNo) {
            alert("로그인이 필요합니다.");
            return;
        }
        try {
            const res = await fetch(`/api/boards/posts/${boardNo}/scrap`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ userId })
            });

            if (res.ok) {
                const wasScrapped = post?.isScrapped;
                setModalMessage(wasScrapped ? "보관이 취소되었습니다." : "보관했습니다.");
                setIsModalOpen(true);
                fetchPostDetail(); // Refresh to get updated count
            }
        } catch (e) {
            console.error("Failed to scrap post", e);
        }
    };

    const handleCommentLike = async (replyNo: number) => {
        if (!userId) {
            alert("로그인이 필요합니다.");
            return;
        }
        try {
            const res = await fetch(`/api/boards/comments/${replyNo}/like`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ userId })
            });

            if (res.ok) {
                await fetchComments();
            }
        } catch (e) {
            console.error("Failed to like comment", e);
        }
    };

    const handleDelete = () => {
        setDeleteModal({
            isOpen: true,
            type: 'confirm',
            message: '게시글을 삭제하시겠습니까?',
            onConfirm: async () => {
                setDeleteModal(prev => ({ ...prev, isOpen: false }));
                try {
                    const res = await fetch(`/api/boards/posts/${boardNo}?userId=${userId}`, {
                        method: 'DELETE',
                    });
                    if (res.ok) {
                        setDeleteModal({
                            isOpen: true,
                            type: 'alert',
                            message: '게시글이 삭제되었습니다.',
                            onConfirm: () => {
                                setDeleteModal(prev => ({ ...prev, isOpen: false }));
                                navigate('/main/board');
                            },
                        });
                    } else {
                        setDeleteModal({
                            isOpen: true,
                            type: 'alert',
                            message: '삭제에 실패했습니다.',
                            onConfirm: () => setDeleteModal(prev => ({ ...prev, isOpen: false })),
                        });
                    }
                } catch (e) {
                    setDeleteModal({
                        isOpen: true,
                        type: 'alert',
                        message: '오류가 발생했습니다.',
                        onConfirm: () => setDeleteModal(prev => ({ ...prev, isOpen: false })),
                    });
                }
            },
        });
    };

    const handleBlockClick = () => {
        setIsBlockConfirmOpen(true);
    };

    const handleBlockConfirm = async () => {
        try {
            const res = await fetch('/api/boards/block', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({
                    userId: userId,
                    blockUserId: post?.writerUserId
                })
            });
            if (res.ok) {
                setModalMessage(`${post?.userNickNm || "익명"}님을 차단했습니다. 이제 해당 사용자의 게시물이 보이지 않습니다.`);
                setIsModalOpen(true);
                setIsBlockConfirmOpen(false);
                // Redirect to list since the current post belongs to blocked user
                setTimeout(() => navigate(-1), 2000);
            }
        } catch (e) {
            console.error(e);
        }
    };

    const handleReportClick = () => {
        setIsReportConfirmOpen(true);
    };

    const handleReportConfirm = () => {
        setIsReportConfirmOpen(false);
        setIsReportInputOpen(true);
    };

    const handleReportSubmit = async () => {
        if (!reportContent.trim()) {
            alert("신고 내용을 입력해주세요.");
            return;
        }

        try {
            const res = await fetch('/api/boards/report', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({
                    reportUserId: userId,
                    targetUserId: post?.writerUserId,
                    boardUrl: window.location.pathname + window.location.search,
                    content: reportContent
                })
            });
            if (res.ok) {
                setModalMessage("관리자에게 신고가 접수되었습니다. 검토 후 조치하겠습니다.");
                setIsModalOpen(true);
                setIsReportInputOpen(false);
                setReportContent("");
            }
        } catch (e) {
            console.error(e);
        }
    };

    const handleEditClick = () => {
        if (!post) return;
        setEditTitle(post.title);
        setEditContent(post.content);
        setEditYoutubeUrl(post.youtubeUrl || "");
        setEditFile(null);
        setEditFilePreview(post.attachFilePath || null);
        setIsEditModalOpen(true);
    };

    const handleUpdate = async () => {
        if (!editTitle.trim() || !editContent.trim()) {
            setModalMessage("제목과 내용을 입력해주세요.");
            setIsModalOpen(true);
            return;
        }

        const formData = new FormData();
        const boardData = {
            boardTypeNo: post?.boardTypeNo,
            title: editTitle,
            content: editContent,
            userId: userId,
            youtubeUrl: editYoutubeUrl,
            maskingYn: post?.maskingYn || "N",
            deleteFile: !editFilePreview && !!post?.attachFilePath
        };

        formData.append("data", new Blob([JSON.stringify(boardData)], { type: "application/json" }));
        if (editFile) {
            formData.append("file", editFile);
        }

        try {
            const res = await fetch(`/api/boards/posts/${boardNo}`, {
                method: 'PUT',
                body: formData,
            });

            if (res.ok) {
                setIsEditModalOpen(false);
                setModalMessage("게시글이 수정되었습니다.");
                setIsModalOpen(true);
                fetchPostDetail();
            } else {
                setModalMessage("수정에 실패했습니다.");
                setIsModalOpen(true);
            }
        } catch (e) {
            console.error("Failed to update post", e);
            setModalMessage("오류가 발생했습니다.");
            setIsModalOpen(true);
        }
    };

    const handleFileChange = (e: React.ChangeEvent<HTMLInputElement>) => {
        if (e.target.files && e.target.files.length > 0) {
            const selectedFile = e.target.files[0];
            const validation = validateFileSize(selectedFile);
            if (!validation.isValid) {
                setModalMessage(validation.message);
                setIsModalOpen(true);
                if (editFileInputRef.current) editFileInputRef.current.value = '';
                return;
            }
            setEditFile(selectedFile);
            setEditFilePreview(URL.createObjectURL(selectedFile));
        }
    };

    const formatDate = (dateStr: string) => {
        if (!dateStr || typeof dateStr !== 'string' || dateStr.length < 12) return dateStr;
        // Format: YYYY.MM.DD AM/PM HH:MM:SS
        const y = dateStr.substring(0, 4);
        const m = dateStr.substring(4, 6);
        const d = dateStr.substring(6, 8);
        const hStr = dateStr.substring(8, 10);
        const min = dateStr.substring(10, 12);
        const sec = dateStr.length >= 14 ? dateStr.substring(12, 14) : '00';

        let h = parseInt(hStr);
        const ampm = h >= 12 ? '오후' : '오전';
        h = h % 12;
        if (h === 0) h = 12;

        return `${y}.${m}.${d} ${ampm} ${String(h).padStart(2, '0')}:${min}:${sec}`;
    };

    const getEmbedUrl = (url: string) => {
        let videoId = "";
        if (url.includes("youtube.com/watch?v=")) {
            videoId = url.split("v=")[1];
        } else if (url.includes("youtu.be/")) {
            videoId = url.split("youtu.be/")[1];
        } else if (url.includes("youtube.com/embed/")) {
            return url;
        }

        if (videoId) {
            const ampersandPosition = videoId.indexOf('&');
            if (ampersandPosition !== -1) {
                videoId = videoId.substring(0, ampersandPosition);
            }
            return `https://www.youtube.com/embed/${videoId}`;
        }
        return url;
    };

    if (!post) {
        return <div className="p-4 text-center">Loading...</div>;
    }

    const boardName = post.boardTypeNm || "밴디톡";
    const isAuthor = post.writerUserId === userId;

    return (
        <div className="flex flex-col bg-white font-['Pretendard'] min-h-full" style={{ fontFamily: '"Pretendard", sans-serif' }}>
            {/* Header */}
            <div className="flex items-center px-4 py-4 bg-white sticky top-0 z-10 border-b border-gray-100">
                <button onClick={() => navigate(-1)} className="text-gray-600 mr-4">
                    <FaChevronLeft size={24} />
                </button>
                <h1 className="top-room-detail-title">{boardName}</h1>
                <div className="ml-auto flex items-center gap-3">
                    {!isAuthor ? (
                        <>
                            <button
                                onClick={handleBlockClick}
                                className="bg-gray-50 text-gray-500 px-3 py-1.5 rounded-lg text-xs font-bold hover:bg-gray-100 transition-colors flex items-center gap-1"
                            >
                                <FaBan />
                                <span>차단</span>
                            </button>
                            <button
                                onClick={handleReportClick}
                                className="bg-orange-50 text-orange-500 px-3 py-1.5 rounded-lg text-xs font-bold hover:bg-orange-100 transition-colors flex items-center gap-1"
                            >
                                <FaExclamationTriangle />
                                <span>신고</span>
                            </button>
                        </>
                    ) : (
                        <button
                            onClick={handleDelete}
                            className="bg-red-50 text-red-500 px-3 py-1.5 rounded-lg text-xs font-bold hover:bg-red-100 transition-colors flex items-center gap-1"
                        >
                            <FaTimes />
                            <span>삭제</span>
                        </button>
                    )}
                </div>
            </div>

            <div className="flex-1 pb-[calc(130px+var(--safe-bottom))]">
                {/* Post Content */}
                <div className="p-5 bg-[#F9FAFB] m-4 rounded-xl shadow-sm border border-gray-100 relative">
                    <SectionTitle className="!mt-0 mb-4 flex items-center justify-between">
                        <span className="flex-1 min-w-0 truncate">{post.title}</span>
                    </SectionTitle>

                    <div className="flex items-center mb-4 pb-4 border-b border-gray-200">
                        <div className="mr-2 flex-shrink-0">
                            <UserAvatar 
                                userId={post.writerUserId} 
                                size="w-8 h-8" 
                                isAnonymous={post.maskingYn === 'Y'} 
                                onClick={() => {
                                    if (post.maskingYn !== 'Y') {
                                        setSelectedUserId(post.writerUserId);
                                        setIsProfileModalOpen(true);
                                    }
                                }}
                            />
                        </div>
                        <div>
                            <div 
                                className={`text-sm font-bold text-gray-800 ${post.maskingYn !== 'Y' ? 'cursor-pointer hover:underline hover:text-[#00BDF8]' : ''}`}
                                onClick={() => {
                                    if (post.maskingYn !== 'Y') {
                                        setSelectedUserId(post.writerUserId);
                                        setIsProfileModalOpen(true);
                                    }
                                }}
                                title={post.maskingYn !== 'Y' ? "프로필 보기" : undefined}
                            >
                                {post.userNickNm || "익명"}
                            </div>
                            <div className="text-xs text-gray-500">{formatDate(post.regDate)} · 조회 {post.viewCnt ?? 0}</div>
                        </div>
                    </div>

                    <div className="text-gray-800 text-sm leading-relaxed whitespace-pre-line mb-6 min-h-[100px]">
                        {post.content}
                    </div>

                    {/* 투표 (있는 글만 표시) */}
                    {boardNo && <BoardVoteBox boardNo={boardNo} />}

                    {/* Attached Image */}
                    {post.attachFilePath && (
                        <div className="mb-6">
                            <img
                                src={post.attachFilePath}
                                alt="첨부 이미지"
                                className="max-w-full h-auto rounded-lg"
                                onError={(e) => {
                                    (e.target as HTMLImageElement).style.display = 'none';
                                }}
                            />
                        </div>
                    )}

                    {/* YouTube Video */}
                    {post.youtubeUrl && (
                        <div className="mb-6 aspect-video">
                            <iframe
                                src={getEmbedUrl(post.youtubeUrl)}
                                title="YouTube video player"
                                className="w-full h-full rounded-lg"
                                allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture"
                                allowFullScreen
                            ></iframe>
                        </div>
                    )}

                    <div className="flex justify-end gap-3 text-gray-400 text-sm items-center">
                        {isAuthor && (
                            <div className="flex items-center gap-1 cursor-pointer text-[#0E3B46] mr-1" onClick={handleEditClick}>
                                <FaEdit /> <span className="text-xs">수정</span>
                            </div>
                        )}
                        <div className="flex items-center gap-1 cursor-pointer text-red-500" onClick={handleLike}>
                            {post.isLiked ? <FaHeart className="text-red-500" /> : <FaRegHeart className="text-red-500" />} <span>({post.likeCnt})</span>
                        </div>
                        <div className="flex items-center gap-1 text-gray-400">
                            <FaRegCommentDots /> <span>({comments.length})</span>
                        </div>
                        <div className={`flex items-center gap-1 cursor-pointer ${post.isScrapped ? 'text-gray-800' : 'text-gray-400'}`} onClick={handleScrap}>
                            {post.isScrapped ? <FaBookmark className="text-[#0E3B46]" /> : <FaRegBookmark />} <span>({post.scrapCnt || 0})</span>
                        </div>
                    </div>
                </div>

                {/* Comments Section */}
                <div className="px-4">
                    <SectionTitle className="!mt-0 mb-4">댓글</SectionTitle>

                    <div className="space-y-6">
                        {comments.length === 0 ? (
                            <div className="text-center text-gray-400 text-sm py-4">댓글이 없습니다. 첫 댓글을 남겨보세요!</div>
                        ) : (() => {
                            // Organize comments: Roots then Children
                            const roots = comments.filter(c => !c.parentReplyNo);
                            const children = comments.filter(c => c.parentReplyNo);
                            const organizedComments: Comment[] = [];

                            roots.forEach(root => {
                                organizedComments.push(root);
                                const myChildren = children.filter(c => c.parentReplyNo === root.replyNo);
                                organizedComments.push(...myChildren);
                            });

                            return organizedComments.map((comment) => (
                                <div key={comment.replyNo} className={`border-b border-gray-100 pb-4 last:border-0 ${comment.parentReplyNo ? 'ml-10 bg-gray-50 p-3 rounded-lg' : ''}`}>
                                    <div className="flex justify-between items-start mb-1">
                                        <div className="flex gap-2 w-full">
                                            {/* Comment User Icon */}
                                            <div className="flex-shrink-0">
                                                <UserAvatar 
                                                    userId={comment.replyUserId} 
                                                    size="w-8 h-8" 
                                                    isAnonymous={comment.maskingYn === 'Y'} 
                                                    onClick={() => {
                                                        if (comment.maskingYn !== 'Y') {
                                                            setSelectedUserId(comment.replyUserId);
                                                            setIsProfileModalOpen(true);
                                                        }
                                                    }}
                                                />
                                            </div>
                                            <div className="w-full">
                                                <div className="flex items-center gap-2">
                                                    <span 
                                                        className={`font-bold text-sm ${comment.replyUserId === post.writerUserId ? 'text-[#00BDF8]' : 'text-gray-800'} ${comment.maskingYn !== 'Y' ? 'cursor-pointer hover:underline hover:text-[#00BDF8]' : ''}`}
                                                        onClick={() => {
                                                            if (comment.maskingYn !== 'Y') {
                                                                setSelectedUserId(comment.replyUserId);
                                                                setIsProfileModalOpen(true);
                                                            }
                                                        }}
                                                        title={comment.maskingYn !== 'Y' ? "프로필 보기" : undefined}
                                                    >
                                                        {getCommentAuthorDisplay(comment)}
                                                    </span>
                                                </div>
                                                <div className="text-xs text-gray-400">{formatDate(comment.regDate)}</div>
                                                <p className="text-gray-800 text-sm mt-1 break-all whitespace-pre-wrap">{comment.content}</p>

                                                {/* Reply Input Form */}
                                                {replyingTo === comment.replyNo && (
                                                    <div className="mt-3 flex flex-col gap-2">
                                                        <div className="flex items-center gap-2">
                                                            <div className="flex flex-col items-center flex-shrink-0 cursor-pointer select-none" onClick={() => setIsReplyAnonymous(!isReplyAnonymous)}>
                                                                <div className={`w-3.5 h-3.5 rounded border flex items-center justify-center transition-colors ${isReplyAnonymous ? 'bg-[#00BDF8] border-[#00BDF8]' : 'bg-white border-gray-300'}`}>
                                                                    {isReplyAnonymous && <div className="w-1 h-1 bg-white rounded-full"></div>}
                                                                </div>
                                                                <span className="text-[9px] text-gray-500 mt-0.5 font-medium">익명</span>
                                                            </div>
                                                            <textarea
                                                                ref={replyTextareaRef}
                                                                className="flex-1 bg-white border border-gray-300 rounded-lg px-3 py-2 text-sm focus:outline-none focus:border-[#00BDF8] resize-none overflow-hidden"
                                                                placeholder="답글을 입력하세요..."
                                                                value={replyInput}
                                                                onChange={(e) => setReplyInput(e.target.value)}
                                                                autoFocus
                                                                rows={1}
                                                                style={{ minHeight: '38px', maxHeight: '100px' }}
                                                            />
                                                            <button
                                                                onClick={() => handleSubmitReply(comment.replyNo)}
                                                                className="bg-[#00BDF8] text-white text-xs px-3 py-2 rounded-lg whitespace-nowrap mb-0.5"
                                                            >
                                                                등록
                                                            </button>
                                                        </div>
                                                    </div>
                                                )}
                                            </div>
                                        </div>

                                        <div className="flex gap-2 mt-1 flex-shrink-0">
                                            {/* Reply Button (Only for root comments) */}
                                            {!comment.parentReplyNo && (
                                                <button
                                                    onClick={() => handleReplyClick(comment)}
                                                    className="flex items-center gap-1 text-gray-500 text-xs bg-gray-100 px-2 py-1 rounded-full hover:bg-gray-200"
                                                >
                                                    <FaRegCommentDots />
                                                </button>
                                            )}
                                            <button
                                                onClick={() => handleCommentLike(comment.replyNo)}
                                                className="flex items-center gap-1 text-xs bg-red-50 px-2 py-1 rounded-full cursor-pointer hover:bg-red-100 transition-colors text-red-500"
                                            >
                                                {comment.isLiked ? <FaHeart className="text-red-500" /> : <FaRegHeart className="text-red-500" />} <span>({comment.likeCnt || 0})</span>
                                            </button>
                                        </div>
                                    </div>
                                </div>
                            ));
                        })()}
                    </div>
                </div>
            </div>

            {/* Main Input Footer */}
            <div className="fixed bottom-[calc(var(--nav-height)+var(--safe-bottom))] left-0 right-0 bg-white border-t border-gray-200 p-3 z-[60]">
                <div className="relative bg-[#F3F4F6] rounded-xl flex items-center p-2 gap-2">
                    <div className="flex flex-col items-center ml-1 flex-shrink-0 cursor-pointer select-none" onClick={() => setIsAnonymous(!isAnonymous)}>
                        <div className={`w-3.5 h-3.5 rounded border flex items-center justify-center transition-colors ${isAnonymous ? 'bg-[#00BDF8] border-[#00BDF8]' : 'bg-white border-gray-300'}`}>
                            {isAnonymous && <div className="w-1 h-1 bg-white rounded-full"></div>}
                        </div>
                        <span className="text-[9px] text-gray-500 mt-0.5 font-medium leading-none">익명</span>
                    </div>
                    <textarea
                        ref={commentTextareaRef}
                        className="flex-1 bg-transparent border-none focus:ring-0 text-sm px-1 py-1 text-gray-700 placeholder-gray-400 resize-none overflow-hidden"
                        placeholder="따뜻한 댓글을 남겨주세요."
                        value={commentInput}
                        onChange={(e) => setCommentInput(e.target.value)}
                        rows={1}
                        style={{ minHeight: '24px', maxHeight: '100px' }}
                    />
                    <button
                        onClick={handleSubmitComment}
                        className="bg-[#00BDF8] text-white text-xs font-bold px-4 py-2 rounded-lg whitespace-nowrap mb-0.5"
                    >
                        전송
                    </button>
                </div>
            </div>

            {/* Edit Modal */}
            {isEditModalOpen && (
                <div className="fixed inset-0 z-[100] flex items-center justify-center bg-black bg-opacity-50 p-4">
                    <div className="bg-white rounded-2xl w-full max-w-lg flex flex-col max-h-[90vh] shadow-2xl overflow-hidden">
                        <div className="flex justify-between items-center p-5 border-b border-gray-100">
                            <h2 className="text-sm font-bold text-gray-800">게시글 수정</h2>
                            <button onClick={() => setIsEditModalOpen(false)} className="text-gray-400 hover:text-gray-600 transition-colors">
                                <FaTimes size={20} />
                            </button>
                        </div>
                        
                        <div className="flex-1 overflow-y-auto p-6 space-y-5">
                            <div>
                                <label className="block text-sm font-semibold text-gray-700 mb-2">제목</label>
                                <input
                                    type="text"
                                    className="w-full border border-gray-200 rounded-xl px-4 py-3 focus:outline-none focus:ring-2 focus:ring-[#00BDF8] focus:border-transparent transition-all text-[13px]"
                                    placeholder="제목을 입력하세요"
                                    value={editTitle}
                                    onChange={(e) => setEditTitle(e.target.value)}
                                />
                            </div>
                            
                            <div>
                                <label className="block text-sm font-semibold text-gray-700 mb-2">내용</label>
                                <textarea
                                    className="w-full border border-gray-200 rounded-xl px-4 py-3 h-48 focus:outline-none focus:ring-2 focus:ring-[#00BDF8] focus:border-transparent transition-all resize-none text-[13px]"
                                    placeholder="내용을 입력하세요"
                                    value={editContent}
                                    onChange={(e) => setEditContent(e.target.value)}
                                />
                            </div>

                            <div>
                                <label className="block text-sm font-semibold text-gray-700 mb-2">이미지 첨부 (선택)</label>
                                <div className="space-y-3">
                                    <button 
                                        onClick={() => editFileInputRef.current?.click()}
                                        className="w-full flex items-center justify-center gap-2 border-2 border-dashed border-gray-200 rounded-xl py-4 text-gray-500 hover:border-[#00BDF8] hover:text-[#00BDF8] hover:bg-blue-50 transition-all"
                                    >
                                        <FaImage />
                                        <span className="text-sm font-medium">이미지 변경하기</span>
                                    </button>
                                    <input
                                        type="file"
                                        ref={editFileInputRef}
                                        className="hidden"
                                        accept="image/*"
                                        onChange={handleFileChange}
                                    />
                                    {editFilePreview && (
                                        <div className="relative rounded-xl overflow-hidden border border-gray-100 shadow-sm inline-block">
                                            <img src={editFilePreview} alt="Preview" className="max-w-full h-40 object-cover" />
                                            <button 
                                                onClick={() => {
                                                    setEditFile(null);
                                                    setEditFilePreview(null);
                                                }}
                                                className="absolute top-2 right-2 bg-black bg-opacity-50 text-white rounded-full p-1.5 hover:bg-opacity-70 transition-all"
                                            >
                                                <FaTimes size={12} />
                                            </button>
                                        </div>
                                    )}
                                </div>
                            </div>

                            <div>
                                <label className="block text-sm font-semibold text-gray-700 mb-2">유튜브 URL (선택)</label>
                                <input
                                    type="text"
                                    className="w-full border border-gray-200 rounded-xl px-4 py-3 focus:outline-none focus:ring-2 focus:ring-[#00BDF8] focus:border-transparent transition-all text-[13px]"
                                    placeholder="https://www.youtube.com/..."
                                    value={editYoutubeUrl}
                                    onChange={(e) => setEditYoutubeUrl(e.target.value)}
                                />
                            </div>
                        </div>
                        
                        <div className="p-5 bg-gray-50 border-t border-gray-100 flex gap-3">
                            <button
                                onClick={() => setIsEditModalOpen(false)}
                                className="flex-1 py-3.5 border border-gray-200 rounded-xl text-gray-600 font-bold hover:bg-gray-100 transition-all"
                            >
                                취소
                            </button>
                            <button
                                onClick={handleUpdate}
                                className="flex-1 py-3.5 bg-[#00BDF8] text-white rounded-xl font-bold shadow-lg shadow-blue-100 hover:bg-[#00aee5] transition-all"
                            >
                                수정완료
                            </button>
                        </div>
                    </div>
                </div>
            )}

            <CommonModal
                isOpen={isModalOpen}
                type="alert"
                message={modalMessage}
                onConfirm={() => setIsModalOpen(false)}
            />
            <CommonModal
                isOpen={deleteModal.isOpen}
                type={deleteModal.type}
                message={deleteModal.message}
                onConfirm={deleteModal.onConfirm}
                onCancel={() => setDeleteModal(prev => ({ ...prev, isOpen: false }))}
            />
            <CommonModal
                isOpen={isBlockConfirmOpen}
                type="confirm"
                message={`정말 ${post?.userNickNm || "익명"}님을 차단하시겠습니까?\n(차단 시 ${post?.userNickNm || "익명"}님이 작성한 모든 게시물은 보이지 않습니다.)`}
                onConfirm={handleBlockConfirm}
                onCancel={() => setIsBlockConfirmOpen(false)}
            />

            {/* Report Confirmation Modal */}
            <CommonModal
                isOpen={isReportConfirmOpen}
                type="confirm"
                message="해당 게시글을 관리자에게 신고하시겠습니까?"
                onConfirm={handleReportConfirm}
                onCancel={() => setIsReportConfirmOpen(false)}
            />

            {/* Report Input Modal */}
            {isReportInputOpen && (
                <div className="fixed inset-0 z-[110] flex items-center justify-center bg-black bg-opacity-50 p-4">
                    <div className="bg-white rounded-2xl w-full max-w-sm flex flex-col shadow-2xl overflow-hidden border border-gray-100">
                        <div className="p-5 border-b border-gray-50 bg-[#F9FAFB]">
                            <h2 className="text-sm font-bold text-gray-800 flex items-center gap-2">
                                <FaExclamationTriangle className="text-orange-500" />
                                신고 사유 입력
                            </h2>
                        </div>
                        <div className="p-5">
                            <textarea
                                className="w-full border border-gray-200 rounded-xl px-4 py-3 h-32 focus:outline-none focus:ring-2 focus:ring-[#00BDF8] focus:border-transparent transition-all resize-none text-[13px]"
                                placeholder="신고 사유를 입력해주세요."
                                value={reportContent}
                                onChange={(e) => setReportContent(e.target.value)}
                                autoFocus
                            />
                        </div>
                        <div className="p-4 bg-gray-50 flex gap-3">
                            <button
                                onClick={() => setIsReportInputOpen(false)}
                                className="flex-1 py-2.5 border border-gray-200 rounded-xl text-gray-600 font-bold hover:bg-gray-100 transition-all text-xs"
                            >
                                취소
                            </button>
                            <button
                                onClick={handleReportSubmit}
                                className="flex-1 py-2.5 bg-[#00BDF8] text-white rounded-xl font-bold shadow-md hover:bg-[#00aee5] transition-all text-xs"
                            >
                                신고하기
                            </button>
                        </div>
                    </div>
                </div>
            )}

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

export default BoardDetail;
