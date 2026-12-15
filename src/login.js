const { ipcRenderer } = require('electron');

document.addEventListener('DOMContentLoaded', () => {
    // 1. Auto-login check
    const savedAccount = localStorage.getItem('minecraft-account');
    const savedUsername = localStorage.getItem('minecraft-username');
    
    if (savedAccount) {
        try {
            const acc = JSON.parse(savedAccount);
            ipcRenderer.send('login-success', acc.name);
            return;
        } catch (e) {}
    } else if (savedUsername) {
        ipcRenderer.send('login-success', savedUsername);
        return;
    }

    const btnOffline = document.getElementById('btn-offline');
    const loginOptions = document.getElementById('login-options');
    const offlineLogin = document.getElementById('offline-login');
    const btnBack = document.getElementById('btn-back');
    const btnPlay = document.getElementById('btn-play');
    const usernameInput = document.getElementById('username-input');
    const btnMicrosoft = document.getElementById('btn-microsoft');

    // Microsoft Login
    if (btnMicrosoft) {
        btnMicrosoft.addEventListener('click', async () => {
            const originalHTML = btnMicrosoft.innerHTML;
            btnMicrosoft.innerHTML = '<i class="fa-solid fa-spinner fa-spin"></i> Conectando...';
            btnMicrosoft.disabled = true;
            
            try {
                const authResult = await ipcRenderer.invoke('auth:microsoft');
                if (authResult && authResult.name) {
                    localStorage.setItem('minecraft-account', JSON.stringify(authResult));
                    localStorage.setItem('minecraft-username', authResult.name);
                    if (authResult.skinUrl) {
                        localStorage.setItem('minecraft-skin-url', authResult.skinUrl);
                    } else {
                        localStorage.removeItem('minecraft-skin-url');
                    }
                    ipcRenderer.send('login-success', authResult.name);
                } else {
                    btnMicrosoft.innerHTML = originalHTML;
                    btnMicrosoft.disabled = false;
                }
            } catch (err) {
                console.error(err);
                btnMicrosoft.innerHTML = originalHTML;
                btnMicrosoft.disabled = false;
            }
        });
    }

    // Switch to offline login form
    btnOffline.addEventListener('click', () => {
        loginOptions.style.display = 'none';
        offlineLogin.style.display = 'flex';
        usernameInput.focus();
    });

    // Go back to main options
    btnBack.addEventListener('click', () => {
        offlineLogin.style.display = 'none';
        loginOptions.style.display = 'flex';
    });

    // Handle "Play" button click (Offline)
    btnPlay.addEventListener('click', () => {
        const username = usernameInput.value.trim();
        if (username) {
            // Save username to localStorage
            const hadMsAccount = !!localStorage.getItem('minecraft-account');
            localStorage.setItem('minecraft-username', username);
            localStorage.removeItem('minecraft-account'); // Clear MS account if any
            if (hadMsAccount) {
                localStorage.removeItem('minecraft-skin-url');
            }
            
            // Visual feedback
            btnPlay.innerHTML = '<i class="fa-solid fa-spinner fa-spin"></i> Iniciando...';
            btnPlay.disabled = true;
            
            setTimeout(() => {
                ipcRenderer.send('login-success', username);
            }, 500);
        } else {
            // Shake animation for empty input
            usernameInput.style.animation = 'shake 0.5s';
            setTimeout(() => {
                usernameInput.style.animation = '';
            }, 500);
            usernameInput.focus();
        }
    });

    // Allow pressing Enter to play
    usernameInput.addEventListener('keypress', (e) => {
        if (e.key === 'Enter') {
            btnPlay.click();
        }
    });
});
