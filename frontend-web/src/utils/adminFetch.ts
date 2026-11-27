/**
 * 관리자 API(/api/admin/**) 호출용 fetch
 * - 서버(AdminAuthInterceptor)가 X-User-Id 헤더로 관리자 여부를 확인하므로 로그인 사용자 ID를 함께 보냄
 * - 사용법은 fetch 와 동일
 */
export const adminFetch = (input: string, init: RequestInit = {}): Promise<Response> => {
    const headers = new Headers(init.headers);
    const userId = localStorage.getItem('userId');
    if (userId) headers.set('X-User-Id', userId);
    return fetch(input, { ...init, headers });
};
