(function () {
    'use strict';

    const client = window.LibraryClient;
    const form = document.getElementById('register-form');
    const message = document.getElementById('auth-message');
    const usernameInput = document.getElementById('username');
    const passwordInput = document.getElementById('password');
    const confirmInput = document.getElementById('confirm-password');
    const submitButton = document.getElementById('register-submit');

    function setBusy(busy) {
        submitButton.disabled = busy;
        submitButton.textContent = busy ? '正在创建...' : '创建账号';
        usernameInput.disabled = busy;
        passwordInput.disabled = busy;
        confirmInput.disabled = busy;
    }

    form.addEventListener('submit', async function (event) {
        event.preventDefault();
        client.showMessage(message, '', 'neutral');

        const username = usernameInput.value.trim();
        const password = passwordInput.value;
        const confirmPassword = confirmInput.value;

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
        if (new TextEncoder().encode(password).length > 72) {
            client.showMessage(message, '密码的 UTF-8 长度不能超过 72 字节。', 'error');
            passwordInput.focus();
            return;
        }
        if (password !== confirmPassword) {
            client.showMessage(message, '两次输入的密码不一致。', 'error');
            confirmInput.focus();
            return;
        }

        setBusy(true);
        try {
            const headers = await client.csrfHeader();
            headers['Content-Type'] = 'application/json';
            await client.request('/api/auth/register', {
                method: 'POST',
                headers: headers,
                body: JSON.stringify({username: username, password: password})
            });
            window.location.assign('/login.html?registered=1');
        } catch (error) {
            if (error.status === 409) {
                client.showMessage(message, '用户名已存在，请换一个用户名。', 'error');
                usernameInput.focus();
                usernameInput.select();
            } else {
                client.showMessage(message, error.message, 'error');
            }
            setBusy(false);
        }
    });
})();
