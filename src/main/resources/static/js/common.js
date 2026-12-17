(function () {
    'use strict';

    const DEFAULT_MESSAGES = {
        400: '请求参数不正确，请检查输入内容',
        401: '请先登录',
        403: '请求校验失败，请刷新页面后重试',
        404: '请求的资源不存在',
        409: '数据已存在',
        503: '数据库暂不可用，请稍后重试'
    };

    async function readJson(response) {
        const contentType = response.headers.get('content-type') || '';
        if (!contentType.includes('application/json')) {
            return null;
        }
        try {
            return await response.json();
        } catch (error) {
            return null;
        }
    }

    async function request(url, options) {
        const config = Object.assign({credentials: 'same-origin'}, options || {});
        const headers = new Headers(config.headers || {});
        if (!headers.has('Accept')) {
            headers.set('Accept', 'application/json');
        }
        config.headers = headers;

        let response;
        try {
            response = await fetch(url, config);
        } catch (error) {
            const networkError = new Error('网络连接失败，请确认本机服务正在运行');
            networkError.status = 0;
            throw networkError;
        }

        const data = await readJson(response);
        if (!response.ok) {
            const requestError = new Error(
                (data && data.message) || DEFAULT_MESSAGES[response.status] || ('请求失败（' + response.status + '）')
            );
            requestError.status = response.status;
            requestError.data = data;
            throw requestError;
        }
        return data;
    }

    async function csrf() {
        return request('/api/auth/csrf', {cache: 'no-store'});
    }

    async function csrfHeader() {
        const token = await csrf();
        const headers = {};
        headers[token.headerName] = token.token;
        return headers;
    }

    function redirectToLogin() {
        if (!window.location.pathname.endsWith('/login.html')) {
            window.location.assign('/login.html');
        }
    }

    function formatInteger(value) {
        if (value === null || value === undefined || Number.isNaN(Number(value))) {
            return '—';
        }
        return new Intl.NumberFormat('zh-CN').format(Number(value));
    }

    function formatDecimal(value, digits) {
        if (value === null || value === undefined || !Number.isFinite(Number(value))) {
            return '—';
        }
        return Number(value).toFixed(digits === undefined ? 2 : digits);
    }

    function formatPercent(value, digits) {
        if (value === null || value === undefined || !Number.isFinite(Number(value))) {
            return '—';
        }
        return Number(value).toFixed(digits === undefined ? 1 : digits) + '%';
    }

    function showMessage(element, message, tone) {
        if (!element) {
            return;
        }
        if (!message) {
            element.hidden = true;
            element.textContent = '';
            delete element.dataset.tone;
            return;
        }
        element.textContent = message;
        element.dataset.tone = tone || 'neutral';
        element.hidden = false;
    }

    window.LibraryClient = {
        request: request,
        csrf: csrf,
        csrfHeader: csrfHeader,
        redirectToLogin: redirectToLogin,
        formatInteger: formatInteger,
        formatDecimal: formatDecimal,
        formatPercent: formatPercent,
        showMessage: showMessage
    };
})();
