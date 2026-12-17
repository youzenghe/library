(function () {
    'use strict';

    const client = window.LibraryClient;
    const form = document.getElementById('login-form');
    const message = document.getElementById('auth-message');
    const usernameInput = document.getElementById('username');
    const passwordInput = document.getElementById('password');
    const submitButton = document.getElementById('login-submit');

    if (new URLSearchParams(window.location.search).get('registered') === '1') {
        client.showMessage(message, '注册成功，请使用新账号登录。', 'success');
    }

    function setBusy(busy) {
        submitButton.disabled = busy;
        submitButton.textContent = busy ? '正在登录...' : '登录';
        usernameInput.disabled = busy;
        passwordInput.disabled = busy;
    }

    form.addEventListener('submit', async function (event) {
        event.preventDefault();
        client.showMessage(message, '', 'neutral');

        const username = usernameInput.value.trim();
        const password = passwordInput.value;
        if (!/^[A-Za-z0-9_]{3,32}$/.test(username)) {
            client.showMessage(message, '用户名需为 3～32 位字母、数字或下划线。', 'error');
            usernameInput.focus();
            return;
        }
        if (password.length < 8 || password.length > 72) {
            client.showMessage(message, '密码长度需为 8～72 个字符。', 'error');
            passwordInput.focus();
            return;
        }

        setBusy(true);
        try {
            const headers = await client.csrfHeader();
            const body = new URLSearchParams();
            body.set('username', username);
            body.set('password', password);
            await client.request('/api/auth/login', {
                method: 'POST',
                headers: headers,
                body: body
            });
            window.location.assign('/');
        } catch (error) {
            if (error.status === 401) {
                client.showMessage(message, '用户名或密码不正确，请重新输入。', 'error');
            } else {
                client.showMessage(message, error.message, 'error');
            }
            setBusy(false);
            passwordInput.select();
        }
    });
})();
