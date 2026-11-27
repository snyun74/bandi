import React, { useEffect, useState } from 'react';
import { Outlet, useNavigate } from 'react-router-dom';
import CommonModal from './CommonModal';

/**
 * 관리자 화면 가드
 * - 주소를 직접 입력해 들어와도 서버에서 관리자 여부(ADMIN_YN = 'Y')를 확인한 뒤에만 화면을 그림
 * - 확인 전에는 아무것도 그리지 않아 하위 관리자 페이지의 API 호출도 일어나지 않음
 * ※ 화면 차단용이며, API 직접 호출 차단은 서버 인증 적용 후 별도 처리 필요
 */
const RequireAdmin: React.FC = () => {
    const navigate = useNavigate();
    const [status, setStatus] = useState<'checking' | 'allowed' | 'denied'>('checking');

    useEffect(() => {
        const userId = localStorage.getItem('userId');
        let cancelled = false;
        (async () => {
            let isAdmin = false;
            if (userId) {
                try {
                    const res = await fetch(`/api/user/profile/${encodeURIComponent(userId)}`);
                    if (res.ok) {
                        const data = await res.json();
                        isAdmin = data?.adminYn === 'Y';
                    }
                } catch (e) {
                    console.error('관리자 권한 확인 실패:', e);
                }
            }
            if (!cancelled) setStatus(isAdmin ? 'allowed' : 'denied');
        })();
        return () => { cancelled = true; };
    }, []);

    if (status === 'allowed') return <Outlet />;
    if (status === 'checking') return null;

    return (
        <CommonModal
            isOpen
            type="alert"
            message="접근 권한이 없는 페이지입니다."
            onConfirm={() => navigate('/main', { replace: true })}
        />
    );
};

export default RequireAdmin;
