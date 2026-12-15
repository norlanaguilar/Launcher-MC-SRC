const { ipcRenderer } = require('electron');

const video = document.getElementById('splash-video');
const loadingBar = document.getElementById('loading-bar');

video.addEventListener('timeupdate', () => {
    if (video.duration) {
        const progress = (video.currentTime / video.duration) * 100;
        loadingBar.style.width = `${progress}%`;
    }
});

video.addEventListener('ended', () => {
    // A small delay after video ends to make transition smooth
    setTimeout(() => {
        ipcRenderer.send('splash-finished');
    }, 500);
});

// Fallback in case video fails to load or is too short
video.addEventListener('error', () => {
    console.error('Error loading video');
    let progress = 0;
    const interval = setInterval(() => {
        progress += 2;
        loadingBar.style.width = `${progress}%`;
        if (progress >= 100) {
            clearInterval(interval);
            ipcRenderer.send('splash-finished');
        }
    }, 100);
});
