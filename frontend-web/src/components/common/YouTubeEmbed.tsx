import React from 'react';

/**
 * iOS 앱에서 화면 안 영상(iframe) 로드를 외부 링크로 처리하던 문제가 수정된 첫 빌드 번호.
 * 이 빌드 미만의 iOS 앱에서는 iframe 을 불러오는 순간 유튜브 앱이 열리므로 썸네일로 대체한다.
 * (수정 내용: frontend-mobile/App.tsx onShouldStartLoadWithRequest 의 isTopFrame 처리)
 */
export const IOS_IFRAME_FIXED_BUILD = 7;

interface YouTubeEmbedProps {
    /** 원본 유튜브 주소 (watch, youtu.be, shorts, embed 형식 지원) */
    url: string;
    /** 바깥 영역 클래스 (기본: 16:9) */
    className?: string;
    title?: string;
}

/** 유튜브 영상 ID 추출 (없으면 null) */
export const getYouTubeVideoId = (url: string): string | null => {
    if (!url) return null;
    const patterns = [
        /youtube\.com\/watch\?(?:.*&)?v=([A-Za-z0-9_-]{6,})/,
        /youtu\.be\/([A-Za-z0-9_-]{6,})/,
        /youtube\.com\/embed\/([A-Za-z0-9_-]{6,})/,
        /youtube\.com\/shorts\/([A-Za-z0-9_-]{6,})/,
    ];
    for (const p of patterns) {
        const m = url.match(p);
        if (m) return m[1];
    }
    return null;
};

/** 수정 전 빌드의 iOS 앱(웹뷰)인지 */
const isLegacyIosApp = (): boolean => {
    if (typeof window === 'undefined') return false;
    const w = window as Window & { __appVersionCode?: number; ReactNativeWebView?: unknown };
    const isIos = /iPhone|iPad|iPod/i.test(navigator.userAgent);
    const isApp = w.__appVersionCode !== undefined || !!w.ReactNativeWebView;
    return isIos && isApp && (w.__appVersionCode ?? 0) < IOS_IFRAME_FIXED_BUILD;
};

/** 외부 링크 열기 (앱: 외부 앱/브라우저, 웹: 새 창) */
const openExternal = (url: string) => {
    const w = window as Window & { ReactNativeWebView?: { postMessage: (msg: string) => void } };
    if (w.ReactNativeWebView) {
        try {
            w.ReactNativeWebView.postMessage(JSON.stringify({ type: 'OPEN_EXTERNAL_URL', url }));
            return;
        } catch (e) {
            console.warn('ReactNativeWebView postMessage failed', e);
        }
    }
    window.open(url, '_blank', 'noopener,noreferrer');
};

/**
 * 유튜브 영상 표시
 * - 일반: 화면 안에서 재생 (iframe)
 * - 수정 전 iOS 앱: 썸네일 + 재생 버튼 → 누르면 유튜브 앱/브라우저로 열기
 */
const YouTubeEmbed: React.FC<YouTubeEmbedProps> = ({ url, className = 'aspect-video', title = 'YouTube video player' }) => {
    const videoId = getYouTubeVideoId(url);
    const watchUrl = videoId ? `https://www.youtube.com/watch?v=${videoId}` : url;

    if (isLegacyIosApp()) {
        return (
            <div className={`relative w-full overflow-hidden rounded-lg bg-black ${className}`}>
                {videoId && (
                    <img
                        src={`https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`}
                        alt="유튜브 영상 미리보기"
                        className="absolute inset-0 w-full h-full object-cover opacity-90"
                    />
                )}
                <button
                    type="button"
                    onClick={() => openExternal(watchUrl)}
                    className="absolute inset-0 flex flex-col items-center justify-center gap-2 text-white"
                    aria-label="유튜브에서 영상 보기"
                >
                    <span className="w-16 h-11 rounded-xl bg-red-600 flex items-center justify-center shadow-lg">
                        <svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M8 5v14l11-7z" /></svg>
                    </span>
                    <span className="text-[12px] font-bold bg-black/60 rounded-full px-3 py-1">유튜브에서 보기</span>
                </button>
            </div>
        );
    }

    return (
        <div className={`w-full ${className}`}>
            <iframe
                src={videoId ? `https://www.youtube.com/embed/${videoId}` : url}
                title={title}
                className="w-full h-full rounded-lg"
                allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture"
                allowFullScreen
            ></iframe>
        </div>
    );
};

export default YouTubeEmbed;
