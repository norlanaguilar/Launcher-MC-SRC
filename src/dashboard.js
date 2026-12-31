document.addEventListener('DOMContentLoaded', () => {
    // --- LÓGICA DE AUDIO ---
    const path = require('path');
    const { ipcRenderer } = require('electron');
    ipcRenderer.invoke('app:get-version').then(version => {
        const versionLabel = document.getElementById('launcher-version');
        if (versionLabel && version) versionLabel.textContent = `v${version}`;
    }).catch(error => console.warn('[Launcher] No se pudo leer la versión:', error));
    
    // Lista aleatoria de canciones navideñas en resources/music/
    const bgTracks = [
        path.join(__dirname, '../resources/music/jingle_bell_rock.mp3'),
        path.join(__dirname, '../resources/music/last_christmas.mp3'),
        path.join(__dirname, '../resources/music/feliz_navidad.mp3'),
        path.join(__dirname, '../resources/music/all_i_want_for_christmas.mp3')
    ];
    const playSoundPath = path.join(__dirname, '../resources/sonido del boton jugar.mp3');

    let shuffledQueue = [];
    let lastPlayedTrack = null;

    function getNextBgTrackUrl() {
        if (shuffledQueue.length === 0) {
            shuffledQueue = [...bgTracks];
            for (let i = shuffledQueue.length - 1; i > 0; i--) {
                const j = Math.floor(Math.random() * (i + 1));
                [shuffledQueue[i], shuffledQueue[j]] = [shuffledQueue[j], shuffledQueue[i]];
            }
            if (shuffledQueue.length > 1 && shuffledQueue[0] === lastPlayedTrack) {
                [shuffledQueue[0], shuffledQueue[1]] = [shuffledQueue[1], shuffledQueue[0]];
            }
        }
        lastPlayedTrack = shuffledQueue.shift();
        return 'file://' + lastPlayedTrack.replace(/\\/g, '/');
    }
    
    const bgMusic = new Audio(getNextBgTrackUrl());
    bgMusic.loop = false;
    const playSound = new Audio('file://' + playSoundPath.replace(/\\/g, '/'));
    
    // Cargar preferencias
    const savedVol = localStorage.getItem('music-volume') !== null ? parseFloat(localStorage.getItem('music-volume')) : 0.2;
    const isMuted = localStorage.getItem('music-mute') === 'true';
    
    bgMusic.volume = savedVol;
    bgMusic.muted = isMuted;
    playSound.volume = 0.5; // Ajustar volumen SFX

    bgMusic.addEventListener('ended', () => {
        bgMusic.src = getNextBgTrackUrl();
        if (!bgMusic.muted) {
            bgMusic.play().catch(e => console.warn('Audio next-track error', e));
        }
    });
    
    // Reproducir bgMusic
    bgMusic.play().catch(e => console.warn('Audio auto-play prevented until user interaction', e));
    
    document.body.addEventListener('click', () => {
        if (bgMusic.paused && !bgMusic.muted) {
            bgMusic.play().catch(e => console.log('Audio init on click failed', e));
        }
    }, { once: true });

    // --- UTILIDAD: EXTRAER CARA 2D DE LA SKIN ---
    const fallbackSteveTexture = 'https://textures.minecraft.net/texture/1a4af718455d4aab528e7a61f86fa25e6a369d1768dcb13f7df319a713eb810b';

    function drawLocalSteveFace() {
        const canvas = document.createElement('canvas');
        canvas.width = 64;
        canvas.height = 64;
        const ctx = canvas.getContext('2d');
        ctx.fillStyle = '#c6906b';
        ctx.fillRect(0, 0, 64, 64);
        ctx.fillStyle = '#4a2f1d';
        ctx.fillRect(0, 0, 64, 16);
        ctx.fillRect(0, 16, 8, 8);
        ctx.fillRect(56, 16, 8, 8);
        ctx.fillStyle = '#ffffff';
        ctx.fillRect(8, 28, 16, 8);
        ctx.fillRect(40, 28, 16, 8);
        ctx.fillStyle = '#4a30a8';
        ctx.fillRect(16, 28, 8, 8);
        ctx.fillRect(40, 28, 8, 8);
        ctx.fillStyle = '#a3684a';
        ctx.fillRect(24, 36, 16, 8);
        ctx.fillStyle = '#6b3b24';
        ctx.fillRect(20, 48, 24, 8);
        return canvas.toDataURL();
    }

    function getSkinFaceUrl(url, callback) {
        const img = new Image();
        if (!url.startsWith('file://')) {
            img.crossOrigin = 'Anonymous';
        }
        img.onload = () => {
            try {
                const canvas = document.createElement('canvas');
                canvas.width = 64;
                canvas.height = 64;
                const ctx = canvas.getContext('2d');
                ctx.imageSmoothingEnabled = false;
                ctx.drawImage(img, 8, 8, 8, 8, 0, 0, 64, 64);
                callback(canvas.toDataURL());
            } catch (e) {
                callback(drawLocalSteveFace());
            }
        };
        img.onerror = () => {
            if (url !== fallbackSteveTexture) {
                getSkinFaceUrl(fallbackSteveTexture, callback);
            } else {
                callback(drawLocalSteveFace());
            }
        };
        img.src = url;
    }

    function updateSkinFace(url) {
        getSkinFaceUrl(url, (faceUrl) => {
            const faceImg = document.querySelector('.skin-face img');
            if (faceImg) faceImg.src = faceUrl;
        });
    }

    const displayUsername = document.getElementById('display-username');
    const btnLaunchGame = document.getElementById('btn-launch-game');
    
    // Recuperar el nombre de usuario guardado
    const savedUsername = localStorage.getItem('minecraft-username') || 'Superviviente';
    if (displayUsername) displayUsername.textContent = savedUsername;

    // --- CARGAR ESTADÍSTICAS DEL SERVIDOR ---
    setTimeout(async () => {
        try {
            const { ipcRenderer } = require('electron');
            let uuid = '00000000-0000-0000-0000-000000000000';
            const savedAccStr = localStorage.getItem('minecraft-account');
            
            if (savedAccStr) {
                try {
                    const acc = JSON.parse(savedAccStr);
                    if (acc.uuid) uuid = acc.uuid;
                } catch(e) {}
            } else {
                // Generar UUID Offline (formato UUIDv3 de Minecraft)
                const crypto = require('crypto');
                const md5 = crypto.createHash('md5').update('OfflinePlayer:' + savedUsername).digest();
                md5[6] &= 0x0f; md5[6] |= 0x30;
                md5[8] &= 0x3f; md5[8] |= 0x80;
                let hex = md5.toString('hex');
                uuid = hex.substring(0,8)+'-'+hex.substring(8,12)+'-'+hex.substring(12,16)+'-'+hex.substring(16,20)+'-'+hex.substring(20);
            }

            console.log("Consultando stats para UUID:", uuid);
            const stats = await ipcRenderer.invoke('server:stats', uuid);
            
            let muertes = 0;
            let mobKills = 0;

            if (stats && stats.stats) {
                const customStats = stats.stats['minecraft:custom'] || {};
                muertes = customStats['minecraft:deaths'] || 0;
                mobKills = customStats['minecraft:mob_kills'] || 0;
            }
            
            // Actualizar UI
            const valMuertes = document.querySelector('.info-cards-row.stats-row .stat-card:nth-child(1) .value');
            const valKills = document.querySelector('.info-cards-row.stats-row .stat-card:nth-child(2) .value');
            
            if (valMuertes) valMuertes.textContent = muertes;
            if (valKills) valKills.textContent = mobKills;

        } catch (e) {
            console.warn("Error cargando stats del servidor:", e);
        }
    }, 1000);

    // --- CONSOLA INTEGRADA ---
    const consoleOutput = document.getElementById('game-console-output');
    const btnClearConsole = document.getElementById('btn-clear-console');
    const btnCopyConsole = document.getElementById('btn-copy-console');

    if (btnClearConsole) {
        btnClearConsole.addEventListener('click', () => {
            if (consoleOutput) consoleOutput.textContent = '';
        });
    }

    if (btnCopyConsole) {
        btnCopyConsole.addEventListener('click', () => {
            if (consoleOutput) {
                navigator.clipboard.writeText(consoleOutput.textContent).then(() => {
                    const originalText = btnCopyConsole.innerHTML;
                    btnCopyConsole.innerHTML = '<i class="fa-solid fa-check"></i> Copiado';
                    setTimeout(() => btnCopyConsole.innerHTML = originalText, 2000);
                });
            }
        });
    }

    function logConsole(msg) {
        if (consoleOutput) {
            consoleOutput.textContent += msg + '\n';
            consoleOutput.scrollTop = consoleOutput.scrollHeight;
        }
    }



    // --- INSTALADOR DE JAVA 17 PORTABLE (REQUERIDO PARA FORGE 1.20.1) ---
    function isJava17Compatible(javaExe) {
        const fs = require('fs');
        const { execFileSync } = require('child_process');
        if (!javaExe || !fs.existsSync(javaExe)) return false;
        try {
            const out = execFileSync(javaExe, ['-version'], { encoding: 'utf8', stdio: ['ignore', 'pipe', 'pipe'] });
            return /version\s+"17\./.test(out);
        } catch (err) {
            const combined = `${err.stdout || ''}\n${err.stderr || ''}`;
            return /version\s+"17\./.test(combined);
        }
    }

    async function ensureJava17() {
        const path = require('path');
        const fs = require('fs');
        const https = require('https');
        
        const javaDir = path.join(__dirname, '..', 'resources', 'java17');
        
        // Buscar recursivamente java.exe dentro de javaDir
        function findJava(dir) {
            if (!fs.existsSync(dir)) return null;
            let files = fs.readdirSync(dir);
            for (let f of files) {
                let full = path.join(dir, f);
                if (fs.statSync(full).isDirectory()) {
                    let res = findJava(full);
                    if (res) return res;
                } else if (f === 'java.exe') {
                    if (full.includes('app.asar')) {
                        return full.replace('app.asar', 'app.asar.unpacked');
                    }
                    return full;
                }
            }
            return null;
        }
        
        let existing = findJava(javaDir);
        if (existing) return existing;
        
        logConsole("[Launcher] Instalación de Java 17 no detectada (requerida para Forge 1.20.1).");
        logConsole("[Launcher] Descargando entorno de Java 17 nativo (Adoptium JRE)... Esto puede tardar un par de minutos.");
        
        if (!fs.existsSync(javaDir)) {
            fs.mkdirSync(javaDir, { recursive: true });
        }
        
        return new Promise((resolve, reject) => {
            const zipPath = path.join(__dirname, '..', 'resources', 'java17.zip');
            // Endpoint oficial de Eclipse Temurin JRE 17 x64 para Windows (LTS)
            const url = 'https://api.adoptium.net/v3/binary/latest/17/ga/windows/x64/jre/hotspot/normal/eclipse';
            
            function download(u) {
                https.get(u, (res) => {
                    if (res.statusCode >= 300 && res.statusCode <= 308 && res.headers.location) {
                        download(res.headers.location);
                        return;
                    }
                    if (res.statusCode !== 200) {
                        reject(new Error(`Error al descargar Java 17. Código: ${res.statusCode}`));
                        return;
                    }
                    const file = fs.createWriteStream(zipPath);
                    res.pipe(file);
                    
                    file.on('finish', () => {
                        file.close();
                        logConsole("[Launcher] Descarga de Java 17 finalizada. Descomprimiendo...");
                        try {
                            const AdmZip = require('adm-zip');
                            const zip = new AdmZip(zipPath);
                            zip.extractAllTo(javaDir, true);
                            fs.unlinkSync(zipPath); // Borrar el zip para ahorrar espacio
                            
                            let extractedJava = findJava(javaDir);
                            if (extractedJava) {
                                logConsole("[Launcher] Java 17 configurado y listo para usarse.");
                                resolve(extractedJava);
                            } else {
                                reject(new Error("No se encontró java.exe tras la extracción."));
                            }
                        } catch(e) {
                            reject(e);
                        }
                    });
                }).on('error', err => {
                    fs.unlink(zipPath, () => {});
                    reject(err);
                });
            }
            download(url);
        });
    }

    // Manejar el botón JUGAR principal
    btnLaunchGame.addEventListener('click', async () => {
        playSound.play().catch(e => console.warn(e));
        
        btnLaunchGame.style.pointerEvents = 'none';
        btnLaunchGame.style.background = 'linear-gradient(45deg, #444, #666)';
        btnLaunchGame.style.borderColor = '#888';
        btnLaunchGame.style.boxShadow = 'none';
        btnLaunchGame.innerHTML = 'PREPARANDO...';
        
        try {
            const { Client } = require('minecraft-launcher-core');
            const Handler = require('minecraft-launcher-core/components/handler');
            const { ipcRenderer } = require('electron');
            const path = require('path');
            const fs = require('fs');
            
            const appData = process.env.APPDATA || (process.platform == 'darwin' ? process.env.HOME + '/Library/Preferences' : process.env.HOME + "/.local/share");
            
            let sharedDir = localStorage.getItem('minecraft-dir') || '%appdata%\\.PendejosLaunchers';
            if (sharedDir.includes('%appdata%')) {
                sharedDir = sharedDir.replace('%appdata%', appData);
            }
            if (!fs.existsSync(sharedDir)) fs.mkdirSync(sharedDir, { recursive: true });
            const forgeDir = path.join(sharedDir, 'forge');
            if (!fs.existsSync(forgeDir)) fs.mkdirSync(forgeDir, { recursive: true });
            
            // Verificar e instalar Java 17 (requerido para Forge 1.20.1)
            btnLaunchGame.innerHTML = 'VERIFICANDO JAVA 17...';
            let finalJavaPath = localStorage.getItem('minecraft-java-path');
            
            // Fix si quedó guardada la ruta del asar viejo en la cache de una versión anterior
            if (finalJavaPath && finalJavaPath.includes('app.asar') && !finalJavaPath.includes('app.asar.unpacked')) {
                finalJavaPath = null;
            }

            if (!isJava17Compatible(finalJavaPath)) {
                if (finalJavaPath) {
                    logConsole(`[Launcher] El Java configurado (${finalJavaPath}) no es Java 17. Cambiando a Java 17 para Forge 1.20.1...`);
                }
                finalJavaPath = await ensureJava17();
                localStorage.setItem('minecraft-java-path', finalJavaPath);
                
                const javaPathInput = document.getElementById('java-path');
                if (javaPathInput) javaPathInput.value = finalJavaPath;
            }

            // Descargar Vanilla silenciosamente (Solo activos, sin iniciar juego)
            btnLaunchGame.innerHTML = 'VERIFICANDO ARCHIVOS BASE...';
            logConsole('[Launcher] Verificando e instalando archivos base de Vanilla (solo primera vez o si faltan archivos)...');
            const launcher = new Client();
            launcher.options = {
                root: sharedDir,
                directory: path.join(sharedDir, 'versions', '1.20.1'),
                version: { number: "1.20.1", type: "release" },
                overrides: {
                    url: {
                        meta: 'https://launchermeta.mojang.com',
                        resource: 'https://resources.download.minecraft.net',
                        mavenForge: 'https://files.minecraftforge.net/maven/',
                        defaultRepoForge: 'https://libraries.minecraft.net/',
                        fallbackMaven: 'https://search.maven.org/remotecontent?filepath='
                    }
                }
            };
            
            launcher.on('debug', (e) => logConsole(e));
            const handler = new Handler(launcher);
            
            await handler.getVersion();
            await handler.getJar();
            await handler.getAssets();
            await handler.getClasses(false);
            logConsole('[Launcher] Archivos base verificados correctamente.');

            // Listeners de Forge
            const logHandler = (event, msg) => logConsole(msg);
            const progressHandler = (event, data) => {
                btnLaunchGame.innerHTML = `${data.status.toUpperCase()} ${Math.round(data.percent)}%`;
            };
            
            ipcRenderer.on('forge:log', logHandler);
            ipcRenderer.on('forge:progress', progressHandler);

            btnLaunchGame.innerHTML = 'VERIFICANDO FORGE...';
            await ipcRenderer.invoke('forge:install', finalJavaPath, sharedDir);

            const PACK_VERSION = 'server-navideno-1.20.1-v5';
            const packMarkerPath = path.join(forgeDir, '.pack-version');
            const currentPackVersion = fs.existsSync(packMarkerPath) ? fs.readFileSync(packMarkerPath, 'utf8').trim() : '';
            const needsPackSync = currentPackVersion !== PACK_VERSION;

            const modsPathDir = path.join(forgeDir, 'mods');
            const shadersPathDir = path.join(forgeDir, 'shaderpacks');
            const resourcepacksPathDir = path.join(forgeDir, 'resourcepacks');
            const RELEASE_BASE = 'https://github.com/norlanaguilar/Launcher-MC-SRC/releases/download/server-navideno';

            if (needsPackSync && fs.existsSync(modsPathDir)) {
                logConsole('[Launcher] Limpiando mods antiguos incompatibles antes de instalar Server Navideño 1.20.1...');
                fs.readdirSync(modsPathDir).forEach(f => {
                    if (f.endsWith('.jar')) fs.unlinkSync(path.join(modsPathDir, f));
                });
            }

            let hasMods = !needsPackSync && fs.existsSync(modsPathDir) && fs.readdirSync(modsPathDir).some(f => f.endsWith('.jar'));
            let modsOk = true;
            if (!hasMods) {
                btnLaunchGame.innerHTML = 'DESCARGANDO MODS...';
                logConsole('[Launcher] Descargando mods de Server Navideño...');
                modsOk = await ipcRenderer.invoke('forge:download-zip', `${RELEASE_BASE}/mods.zip`, modsPathDir);
            } else {
                logConsole('[Launcher] Mods ya están instalados. Omitiendo descarga.');
            }

            // Asegurar mod Recuerdos
            try {
                if (!fs.existsSync(modsPathDir)) fs.mkdirSync(modsPathDir, { recursive: true });
                const recuerdosJarPath = path.join(modsPathDir, 'recuerdos-1.0.0.jar');
                if (!fs.existsSync(recuerdosJarPath)) {
                    logConsole('[Launcher] Descargando mod Recuerdos...');
                    const rResp = await fetch('https://raw.githubusercontent.com/norlanaguilar/Launcher-MC-SRC/main/mods/recuerdos-1.0.0.jar');
                    if (rResp.ok) {
                        const buf = Buffer.from(await rResp.arrayBuffer());
                        fs.writeFileSync(recuerdosJarPath, buf);
                        logConsole('[Launcher] Mod Recuerdos instalado.');
                    }
                }
            } catch (e) {
                console.error('Error descargando mod Recuerdos:', e);
            }

            // Asegurar mod CustomSkinLoader (solo cliente)
            try {
                if (!fs.existsSync(modsPathDir)) fs.mkdirSync(modsPathDir, { recursive: true });
                const cslJarName = 'CustomSkinLoader_ForgeV2-14.28.jar';
                const cslJarPath = path.join(modsPathDir, cslJarName);
                if (!fs.existsSync(cslJarPath)) {
                    logConsole('[Launcher] Descargando CustomSkinLoader...');
                    let cResp = await fetch(`https://raw.githubusercontent.com/norlanaguilar/Launcher-MC-SRC/main/mods/${cslJarName}`);
                    if (!cResp.ok) {
                        cResp = await fetch('https://cdn.modrinth.com/data/idMHQ4n2/versions/Rcbx2QhV/CustomSkinLoader_ForgeV2-14.28.jar');
                    }
                    if (cResp.ok) {
                        const buf = Buffer.from(await cResp.arrayBuffer());
                        fs.writeFileSync(cslJarPath, buf);
                        logConsole('[Launcher] CustomSkinLoader instalado.');
                    }
                }
            } catch (e) {
                console.error('Error descargando CustomSkinLoader:', e);
            }

            // Eliminar mods problemáticos o pesados ("cigarette2", "skyvillages") si existieran
            try {
                if (fs.existsSync(modsPathDir)) {
                    fs.readdirSync(modsPathDir).forEach(file => {
                        const low = file.toLowerCase();
                        if ((low.includes('cigarette2') || low.includes('skyvillages')) && file.endsWith('.jar')) {
                            fs.unlinkSync(path.join(modsPathDir, file));
                            logConsole(`[Launcher] Mod eliminado automáticamente: ${file}`);
                        }
                    });
                }
            } catch (e) { console.error(e); }

            // Descargar e instalar shaders de Server Navideño
            let hasShaders = !needsPackSync && fs.existsSync(shadersPathDir) && fs.readdirSync(shadersPathDir).length > 0;
            let shadersOk = true;
            if (!hasShaders) {
                btnLaunchGame.innerHTML = 'DESCARGANDO SHADERS...';
                logConsole('[Launcher] Descargando shaders de Server Navideño...');
                shadersOk = await ipcRenderer.invoke('forge:download-zip', `${RELEASE_BASE}/shaderpacks.zip`, shadersPathDir);
            } else {
                logConsole('[Launcher] Shaders ya están instalados. Omitiendo descarga.');
            }

            // Descargar e instalar resourcepacks de Server Navideño
            let hasResourcepacks = !needsPackSync && fs.existsSync(resourcepacksPathDir) && fs.readdirSync(resourcepacksPathDir).length > 0;
            let rpOk = true;
            if (!hasResourcepacks) {
                btnLaunchGame.innerHTML = 'DESCARGANDO RESOURCEPACKS...';
                logConsole('[Launcher] Descargando resourcepacks de Server Navideño...');
                rpOk = await ipcRenderer.invoke('forge:download-zip', `${RELEASE_BASE}/resourcepacks.zip`, resourcepacksPathDir);
            } else {
                logConsole('[Launcher] Resourcepacks ya están instalados. Omitiendo descarga.');
            }

            // Descargar e instalar configuración de Server Navideño (extrae config/, defaultconfigs/, fancymenu_data/, options.txt en forgeDir)
            let configOk = true;
            if (needsPackSync || !fs.existsSync(path.join(forgeDir, 'config'))) {
                const oldFancyCfg = path.join(forgeDir, 'config', 'fancymenu');
                if (needsPackSync && fs.existsSync(oldFancyCfg)) {
                    fs.rmSync(oldFancyCfg, { recursive: true, force: true });
                }
                btnLaunchGame.innerHTML = 'DESCARGANDO CONFIG...';
                logConsole('[Launcher] Descargando configuración de Server Navideño...');
                configOk = await ipcRenderer.invoke('forge:download-zip', `${RELEASE_BASE}/config.zip`, forgeDir);
            } else {
                logConsole('[Launcher] Configuración ya está instalada. Omitiendo descarga.');
            }

            // Descargar e instalar misiones (FTB Quests) y habilidades (Pufferfish's Skills) sin re-descargar mods/config completo
            const QUESTS_SKILLS_VERSION = 'quests-skills-v1';
            const qsMarkerPath = path.join(forgeDir, '.quests-skills-version');
            const currentQsVersion = fs.existsSync(qsMarkerPath) ? fs.readFileSync(qsMarkerPath, 'utf8').trim() : '';
            const needsQsSync = needsPackSync || currentQsVersion !== QUESTS_SKILLS_VERSION
                || !fs.existsSync(path.join(forgeDir, 'config', 'ftbquests', 'quests', 'data.snbt'))
                || !fs.existsSync(path.join(forgeDir, 'config', 'puffish_skills', 'categories'));
            let qsOk = true;
            if (needsQsSync) {
                btnLaunchGame.innerHTML = 'DESCARGANDO MISIONES...';
                logConsole('[Launcher] Descargando misiones y árbol de habilidades...');
                qsOk = await ipcRenderer.invoke('forge:download-zip', `${RELEASE_BASE}/quests_skills.zip`, forgeDir);
                if (qsOk) {
                    fs.writeFileSync(qsMarkerPath, QUESTS_SKILLS_VERSION);
                }
            } else {
                logConsole('[Launcher] Misiones y habilidades ya están instaladas. Omitiendo descarga.');
            }

            if (needsPackSync && modsOk && shadersOk && rpOk && configOk && qsOk) {
                fs.writeFileSync(packMarkerPath, PACK_VERSION);
            }

            // Descargar e instalar emotes desde GitHub si no existen
            const emotesPathDir = path.join(forgeDir, 'emotes');
            let hasEmotes = fs.existsSync(emotesPathDir) && fs.readdirSync(emotesPathDir).length > 0;
            
            if (!hasEmotes) {
                btnLaunchGame.innerHTML = 'DESCARGANDO EMOTES...';
                logConsole('[Launcher] Descargando emotes...');
                await ipcRenderer.invoke('forge:download-zip', 
                    'https://github.com/norlanaguilar/Launcher-MC-SRC/releases/download/archivos/emote.zip',
                    emotesPathDir
                );
            } else {
                logConsole('[Launcher] Emotes ya están instalados. Omitiendo descarga.');
            }

            // Actualizar lista de mods si estamos en esa pestaña
            loadModsList();

            // Obtener opciones (memoria, etc)
            const ram = localStorage.getItem('minecraft-ram') || '5';
            const memory = { min: "2G", max: ram + "G" };
            
            const jvmArgs = localStorage.getItem('minecraft-jvm-args') || '';
            const customArgs = jvmArgs ? jvmArgs.split(' ') : [];

            // Iniciar en pantalla completa por defecto
            let fsSetting = localStorage.getItem('minecraft-fullscreen');
            if (fsSetting === null) {
                fsSetting = 'true';
                localStorage.setItem('minecraft-fullscreen', 'true');
            }
            if (fsSetting === 'true') {
                customArgs.push('--fullscreen');
            }

            // --- AJUSTES AUTOMÁTICOS ---
            btnLaunchGame.innerHTML = 'APLICANDO AJUSTES...';
            logConsole('[Launcher] Configurando idioma y menú de video...');
            try {
                // 1. Idioma
                const optionsPath = path.join(forgeDir, 'options.txt');
                let optData = fs.existsSync(optionsPath) ? fs.readFileSync(optionsPath, 'utf8') : '';
                if (optData.includes('lang:')) {
                    optData = optData.replace(/^lang:.*$/m, 'lang:es_mx');
                } else {
                    optData += '\nlang:es_mx\n';
                }
                const fahhPackFile = path.join(resourcepacksPathDir, 'Fahh Death Sound.zip');
                if (fs.existsSync(fahhPackFile)) {
                    const resourcePacksLine = optData.match(/^resourcePacks:(.*)$/m);
                    if (resourcePacksLine) {
                        try {
                            const selectedPacks = JSON.parse(resourcePacksLine[1]);
                            const fahhPackId = 'file/Fahh Death Sound.zip';
                            if (Array.isArray(selectedPacks) && !selectedPacks.includes(fahhPackId)) {
                                selectedPacks.push(fahhPackId);
                                optData = optData.replace(/^resourcePacks:.*$/m, `resourcePacks:${JSON.stringify(selectedPacks)}`);
                            }
                        } catch (e) {
                            console.warn('[Launcher] No se pudo activar el paquete de sonido FAHHH:', e);
                        }
                    }
                }
                fs.writeFileSync(optionsPath, optData);

                // 1.5 CustomSkinLoader config para GitHub
                const cslDir = path.join(forgeDir, 'CustomSkinLoader');
                if (!fs.existsSync(cslDir)) fs.mkdirSync(cslDir, { recursive: true });
                const cslConfigPath = path.join(cslDir, 'CustomSkinLoader.json');
                const cslConfig = {
                    "version": "14.28",
                    "loadlist": [
                        {
                            "name": "SupabaseSkins",
                            "type": "Legacy",
                            "checkPNG": false,
                            "model": "auto",
                            "skin": "https://vqgfhssumzuxukwbhiop.supabase.co/storage/v1/object/public/recuerdos/skins/{USERNAME}.png"
                        },
                        {
                            "name": "GitHubSkins",
                            "type": "Legacy",
                            "checkPNG": false,
                            "model": "auto",
                            "skin": "https://raw.githubusercontent.com/norlanaguilar/Launcher-MC-SRC/main/skins/{USERNAME}.png"
                        },
                        {
                            "name": "Mojang",
                            "type": "MojangAPI"
                        }
                    ],
                    "enableDynamicSkull": true,
                    "enableTransparentSkin": true,
                    "ignoreHttpsCertificate": false
                };
                fs.writeFileSync(cslConfigPath, JSON.stringify(cslConfig, null, 4));

                // 2. Fix Konkrete Locals Folder Crash
                const konkreteLocals = path.join(forgeDir, 'config', 'konkrete', 'locals');
                if (!fs.existsSync(konkreteLocals)) fs.mkdirSync(konkreteLocals, { recursive: true });
                
                // 3. Limpiar caché de skins para asegurar que la skin actualizada se aplique en el juego
                const skinCachesDir = path.join(forgeDir, 'CustomSkinLoader', 'caches');
                if (fs.existsSync(skinCachesDir)) {
                    fs.rmSync(skinCachesDir, { recursive: true, force: true });
                    logConsole('[Launcher] Caché de skins limpiada con éxito.');
                }

            } catch (err) {
                logConsole('[Launcher] Error aplicando ajustes: ' + err);
            }

            btnLaunchGame.innerHTML = 'INICIANDO JUEGO...';
            logConsole('[Launcher] Solicitando lanzamiento de Forge...');

            // Pausar música de fondo
            bgMusic.pause();

            // Lanzar
            let auth = { access_token: 'dummy', uuid: '00000000-0000-0000-0000-000000000000', name: savedUsername };
            const savedAccStr = localStorage.getItem('minecraft-account');
            if (savedAccStr) {
                try {
                    auth = JSON.parse(savedAccStr);
                } catch(e) {}
            }

            // Refresh Microsoft credentials immediately before starting Minecraft so
            // online-mode servers receive a current Minecraft session token.
            if (auth.user_properties) {
                btnLaunchGame.innerHTML = 'RENOVANDO SESIÓN...';
                logConsole('[Launcher] Renovando sesión de Microsoft antes de iniciar...');
                auth = await ipcRenderer.invoke('auth:refresh-minecraft-account', auth);
                localStorage.setItem('minecraft-account', JSON.stringify(auth));
                localStorage.setItem('minecraft-username', auth.name);
                if (auth.skinUrl) localStorage.setItem('minecraft-skin-url', auth.skinUrl);
                logConsole('[Launcher] Sesión de Microsoft renovada.');
            }
            
            const shouldHide = localStorage.getItem('hide-launcher') === 'true';
            if (shouldHide) {
                ipcRenderer.send('hide-main-window');
            }
            
            await ipcRenderer.invoke('forge:launch', finalJavaPath, sharedDir, forgeDir, customArgs, auth, memory);
            
            // Reanudar música (si no está muteada por el usuario)
            if (!bgMusic.muted) {
                bgMusic.play().catch(e => console.warn(e));
            }

            if (shouldHide) {
                ipcRenderer.send('show-main-window');
            }
            
            btnLaunchGame.innerHTML = '¡JUEGO EN EJECUCIÓN!';
            
            ipcRenderer.removeListener('forge:log', logHandler);
            ipcRenderer.removeListener('forge:progress', progressHandler);
            
            setTimeout(() => {
                btnLaunchGame.innerHTML = 'JUGAR';
                btnLaunchGame.style.pointerEvents = 'all';
                btnLaunchGame.style.background = '';
                btnLaunchGame.style.borderColor = '';
                btnLaunchGame.style.boxShadow = '';
            }, 3000); // Rehabilitar tras 3 segundos

        } catch (e) {
            console.error(e);
            logConsole(`[ERROR] ${e}`);
            alert('Error iniciando el juego: ' + e);
            btnLaunchGame.innerHTML = 'JUGAR';
            btnLaunchGame.style.pointerEvents = 'all';
            btnLaunchGame.style.background = '';
            btnLaunchGame.style.borderColor = '';
            btnLaunchGame.style.boxShadow = '';
        }
    });

    // --- MANEJO DE PESTAÑAS ---
    const viewInicio = document.getElementById('view-inicio');
    const viewVestidor = document.getElementById('view-vestidor');
    const viewAjustes = document.getElementById('view-ajustes');
    const viewMods = document.getElementById('view-mods');
    const viewConsola = document.getElementById('view-consola');
    const viewRecuerdos = document.getElementById('view-recuerdos');
    const sidebarItems = document.querySelectorAll('.sidebar-item');

    async function loadModsList() {
        const container = document.getElementById('mods-list-container');
        if (!container) return;
        
        const fs = require('fs');
        const path = require('path');
        const appData = process.env.APPDATA || (process.platform == 'darwin' ? process.env.HOME + '/Library/Preferences' : process.env.HOME + "/.local/share");
        let sharedDir = localStorage.getItem('minecraft-dir') || '%appdata%\\.PendejosLaunchers';
        if (sharedDir.includes('%appdata%')) sharedDir = sharedDir.replace('%appdata%', appData);
        
        const modsDir = path.join(sharedDir, 'forge', 'mods');
        
        if (!fs.existsSync(modsDir)) {
            container.innerHTML = '<p style="color: var(--text-dim); text-align: center; width: 100%; padding: 40px 0;">No se han descargado mods aún.</p>';
            return;
        }

        const files = fs.readdirSync(modsDir).filter(f => f.endsWith('.jar'));
        if (files.length === 0) {
            container.innerHTML = '<p style="color: var(--text-dim); text-align: center; width: 100%; padding: 40px 0;">No se han descargado mods aún.</p>';
            return;
        }

        container.innerHTML = '';

        // Crear placeholders rápidos primero
        const cards = {};
        for (const file of files) {
            const card = document.createElement('div');
            card.style.background = 'rgba(0,0,0,0.4)';
            card.style.border = '1px solid rgba(255,255,255,0.1)';
            card.style.borderRadius = '8px';
            card.style.padding = '10px';
            card.style.display = 'flex';
            card.style.alignItems = 'center';
            card.style.gap = '15px';
            
            const iconNode = document.createElement('i');
            iconNode.className = 'fa-solid fa-puzzle-piece fa-spin';
            iconNode.style.fontSize = '2rem';
            iconNode.style.color = 'var(--text-dim)';
            iconNode.style.background = 'rgba(255,255,255,0.05)';
            iconNode.style.padding = '8px';
            iconNode.style.borderRadius = '50%';
            iconNode.style.width = '48px';
            iconNode.style.height = '48px';
            iconNode.style.display = 'flex';
            iconNode.style.alignItems = 'center';
            iconNode.style.justifyContent = 'center';

            const textContainer = document.createElement('div');
            textContainer.style.display = 'flex';
            textContainer.style.flexDirection = 'column';
            textContainer.style.overflow = 'hidden';

            const title = document.createElement('div');
            title.style.fontSize = '1rem';
            title.style.fontWeight = 'bold';
            title.style.color = '#fff';
            title.style.whiteSpace = 'nowrap';
            title.style.textOverflow = 'ellipsis';
            title.style.overflow = 'hidden';
            title.textContent = "Cargando...";

            const subtitle = document.createElement('div');
            subtitle.style.fontSize = '0.8rem';
            subtitle.style.color = '#aaa';
            subtitle.style.whiteSpace = 'nowrap';
            subtitle.style.textOverflow = 'ellipsis';
            subtitle.style.overflow = 'hidden';
            subtitle.textContent = file;
            
            textContainer.appendChild(title);
            textContainer.appendChild(subtitle);
            card.appendChild(iconNode);
            card.appendChild(textContainer);
            container.appendChild(card);

            cards[file] = { card, iconNode, title };
        }

        // Cargar los iconos y metadatos de forma asíncrona para no congelar la UI
        setTimeout(() => {
            const AdmZip = require('adm-zip');
            const crypto = require('crypto');
            let iconCache = {};
            try { iconCache = JSON.parse(localStorage.getItem('mod-icons-cache') || '{}'); } catch (e) {}

            function applyModIcon(file, src, isPixelated = false) {
                const entry = cards[file];
                if (!entry) return;
                const { card, iconNode } = entry;
                if (iconNode.tagName === 'IMG') return;
                const img = document.createElement('img');
                img.src = src;
                img.style.width = '48px';
                img.style.height = '48px';
                img.style.objectFit = 'contain';
                img.style.borderRadius = '10px';
                img.style.background = 'rgba(255,255,255,0.05)';
                if (isPixelated) img.style.imageRendering = 'pixelated';
                img.onerror = () => {
                    const fallback = document.createElement('i');
                    fallback.className = 'fa-solid fa-puzzle-piece';
                    fallback.style.fontSize = '2rem';
                    fallback.style.color = 'var(--primary-red)';
                    fallback.style.background = 'rgba(255,255,255,0.05)';
                    fallback.style.padding = '8px';
                    fallback.style.borderRadius = '50%';
                    fallback.style.width = '48px';
                    fallback.style.height = '48px';
                    fallback.style.display = 'flex';
                    fallback.style.alignItems = 'center';
                    fallback.style.justifyContent = 'center';
                    if (img.parentNode === card) card.replaceChild(fallback, img);
                };
                card.replaceChild(img, iconNode);
            }

            const missingOnline = [];

            // Procesar en lotes pequeños (chunks)
            let i = 0;
            function processNextBatch() {
                const batchSize = 5;
                const end = Math.min(i + batchSize, files.length);

                for (; i < end; i++) {
                    const file = files[i];
                    let logoBase64 = null;
                    let isPixelated = false;
                    let modName = file.replace(/\.jar$/i, '');
                    let modId = '';

                    try {
                        const fullJarPath = path.join(modsDir, file);
                        const zip = new AdmZip(fullJarPath);
                        const entries = zip.getEntries();

                        const tomlEntry = zip.getEntry('META-INF/Forge.mods.toml') || zip.getEntry('META-INF/mods.toml');
                        const candidates = [];
                        if (tomlEntry) {
                            const tomlText = zip.readAsText(tomlEntry);
                            const nameMatch = tomlText.match(/displayName\s*=\s*"([^"]+)"/);
                            if (nameMatch) modName = nameMatch[1];

                            const idMatch = tomlText.match(/modId\s*=\s*"([^"]+)"/);
                            if (idMatch) modId = idMatch[1];

                            const logoMatch = tomlText.match(/logoFile\s*=\s*"([^"]+)"/);
                            if (logoMatch) {
                                const cleanLogo = logoMatch[1].replace(/^\/+/, '').replace(/^(\.\.\/)+/, '');
                                if (cleanLogo && cleanLogo !== 'examplemod.png') {
                                    candidates.push(cleanLogo);
                                }
                            }
                        }

                        candidates.push('pack.png', 'logo.png', 'icon.png', 'META-INF/logo.png', 'META-INF/icon.png');
                        let chosenEntry = null;
                        for (const c of candidates) {
                            const e = zip.getEntry(c);
                            if (e && !e.isDirectory) { chosenEntry = e; break; }
                        }

                        if (!chosenEntry) {
                            chosenEntry = entries.find(e =>
                                !e.isDirectory &&
                                e.entryName.endsWith('.png') &&
                                !e.entryName.includes('/gui/') &&
                                !e.entryName.includes('/textures/') &&
                                (/(^|\/)(icon|logo|.*icon|.*logo)\.png$/i.test(e.entryName) || e.entryName.endsWith('/pack.png'))
                            );
                        }

                        if (!chosenEntry) {
                            chosenEntry = entries.find(e =>
                                !e.isDirectory &&
                                e.entryName.endsWith('.png') &&
                                /\/textures\/items?\/[^/]+\.png$/i.test(e.entryName)
                            );
                            if (chosenEntry) isPixelated = true;
                        }

                        if (chosenEntry) {
                            const buffer = zip.readFile(chosenEntry);
                            logoBase64 = `data:image/png;base64,${buffer.toString('base64')}`;
                        }
                    } catch (e) {
                        console.warn('No se pudo leer mod zip', file, e);
                    }

                    const { iconNode, title } = cards[file];
                    title.textContent = modName;

                    if (logoBase64) {
                        applyModIcon(file, logoBase64, isPixelated);
                    } else if (iconCache[file]) {
                        applyModIcon(file, iconCache[file]);
                    } else {
                        iconNode.className = 'fa-solid fa-puzzle-piece';
                        iconNode.style.color = 'var(--primary-red)';
                        try {
                            const buf = fs.readFileSync(path.join(modsDir, file));
                            const sha1 = crypto.createHash('sha1').update(buf).digest('hex');
                            missingOnline.push({ file, modName, modId, sha1 });
                        } catch (e) {}
                    }
                }

                if (i < files.length) {
                    setTimeout(processNextBatch, 10);
                } else if (missingOnline.length > 0) {
                    // Consultar iconos faltantes en Modrinth por hash SHA-1 y búsqueda
                    (async () => {
                        try {
                            const resp = await fetch('https://api.modrinth.com/v2/version_files', {
                                method: 'POST',
                                headers: { 'Content-Type': 'application/json', 'User-Agent': 'Launcher-MC/1.0' },
                                body: JSON.stringify({ hashes: missingOnline.map(m => m.sha1), algorithm: 'sha1' })
                            });
                            const unmatched = [];
                            if (resp.ok) {
                                const versions = await resp.json();
                                const projectIds = [...new Set(Object.values(versions).map(v => v.project_id))];
                                let iconByProj = {};
                                if (projectIds.length > 0) {
                                    const pResp = await fetch('https://api.modrinth.com/v2/projects?ids=' + encodeURIComponent(JSON.stringify(projectIds)), {
                                        headers: { 'User-Agent': 'Launcher-MC/1.0' }
                                    });
                                    if (pResp.ok) {
                                        const projects = await pResp.json();
                                        projects.forEach(p => { if (p.icon_url) iconByProj[p.id] = p.icon_url; });
                                    }
                                }
                                for (const m of missingOnline) {
                                    const ver = versions[m.sha1];
                                    const iconUrl = ver ? iconByProj[ver.project_id] : null;
                                    if (iconUrl) {
                                        iconCache[m.file] = iconUrl;
                                        applyModIcon(m.file, iconUrl);
                                    } else {
                                        unmatched.push(m);
                                    }
                                }
                            } else {
                                unmatched.push(...missingOnline);
                            }

                            for (const m of unmatched) {
                                const q = (m.modName || m.modId || m.file).replace(/\.jar$/i, '').trim();
                                try {
                                    const sResp = await fetch(`https://api.modrinth.com/v2/search?query=${encodeURIComponent(q)}&limit=1`, {
                                        headers: { 'User-Agent': 'Launcher-MC/1.0' }
                                    });
                                    if (sResp.ok) {
                                        const sData = await sResp.json();
                                        const hit = sData.hits && sData.hits[0];
                                        if (hit && hit.icon_url) {
                                            iconCache[m.file] = hit.icon_url;
                                            applyModIcon(m.file, hit.icon_url);
                                        }
                                    }
                                } catch (e) {}
                            }
                            localStorage.setItem('mod-icons-cache', JSON.stringify(iconCache));
                        } catch (e) {
                            console.warn('Error obteniendo iconos online de mods:', e);
                        }
                    })();
                }
            }

            processNextBatch();
        }, 50);
    }

    sidebarItems.forEach(item => {
        if (item.id === 'btn-check-updates' || item.id === 'btn-logout') return;
        item.addEventListener('click', () => {
            sidebarItems.forEach(i => i.classList.remove('active'));
            item.classList.add('active');

            const labelEl = item.querySelector('span:not(.nav-icon-wrap)');
            const section = labelEl ? labelEl.textContent.trim() : '';
            
            // Ocultar todas
            viewInicio.style.display = 'none';
            viewVestidor.style.display = 'none';
            viewAjustes.style.display = 'none';
            if (viewMods) viewMods.style.display = 'none';
            if (viewConsola) viewConsola.style.display = 'none';
            if (viewRecuerdos) viewRecuerdos.style.display = 'none';
            const viewAct = document.getElementById('view-actualizaciones');
            if (viewAct) viewAct.style.display = 'none';

            // Mostrar seleccionada
            if (section === 'INICIO') {
                viewInicio.style.display = 'flex';
            } else if (section === 'VESTIDOR') {
                viewVestidor.style.display = 'flex';
                if (skinViewer) {
                    const container = document.querySelector('.canvas-wrapper');
                    if (container) {
                        skinViewer.width = container.clientWidth;
                        skinViewer.height = container.clientHeight;
                    }
                }
            } else if (section === 'AJUSTES') {
                viewAjustes.style.display = 'flex';
            } else if (section === 'MODS') {
                if (viewMods) {
                    viewMods.style.display = 'flex';
                    loadModsList();
                }
            } else if (section === 'CONSOLA') {
                if (viewConsola) viewConsola.style.display = 'flex';
            } else if (section === 'RECUERDOS') {
                if (viewRecuerdos) {
                    viewRecuerdos.style.display = 'flex';
                    loadRecuerdosFeed();
                }
            }
        });
    });

    const btnLogout = document.getElementById('btn-logout');
    if (btnLogout) {
        btnLogout.addEventListener('click', () => {
            localStorage.removeItem('minecraft-account');
            localStorage.removeItem('minecraft-username');
            localStorage.removeItem('minecraft-skin-url');
            window.location.href = 'login.html';
        });
    }

    // --- ACTUALIZACIONES ---
    const btnUpdates = document.getElementById('btn-check-updates');
    const updateStatusText = document.getElementById('update-status-text');
    const updateProgressBar = document.getElementById('update-progress-bar');
    const btnStartUpdate = document.getElementById('btn-start-update');

    if (btnUpdates && btnStartUpdate) {
        // Verificar actualizaciones de forma silenciosa al iniciar el dashboard
        setTimeout(() => {
            ipcRenderer.send('check-for-updates');
        }, 3000); // 3 segundos de retraso para no saturar el inicio

        // Al hacer click en el menú lateral de Actualizar, cambiamos la vista
        btnUpdates.addEventListener('click', () => {
            document.querySelectorAll('.sidebar-item').forEach(i => i.classList.remove('active'));
            btnUpdates.classList.add('active');
            
            document.querySelectorAll('.view-container').forEach(v => v.style.display = 'none');
            document.getElementById('view-actualizaciones').style.display = 'flex';
        });

        let updateCheckTimeout;
        btnStartUpdate.addEventListener('click', () => {
            ipcRenderer.send('check-for-updates');
            btnStartUpdate.style.pointerEvents = 'none';
            btnStartUpdate.innerHTML = '<i class="fa-solid fa-spinner fa-spin"></i> Buscando...';
            updateStatusText.innerText = "Conectando con GitHub...";
            updateProgressBar.style.width = '0%';
            
            // Timeout de seguridad en caso de que GitHub no responda
            clearTimeout(updateCheckTimeout);
            updateCheckTimeout = setTimeout(() => {
                if (btnStartUpdate.innerHTML.includes('Buscando')) {
                    updateStatusText.innerText = "Error: Tiempo de espera agotado.";
                    setTimeout(() => {
                        btnStartUpdate.style.pointerEvents = 'all';
                        btnStartUpdate.innerHTML = 'Buscar Actualizaciones';
                    }, 3000);
                }
            }, 15000);
        });

        ipcRenderer.on('update-message', (event, msg) => {
            clearTimeout(updateCheckTimeout);
            updateStatusText.innerText = msg;
            
            if (msg.includes('Error') || msg.includes('última versión')) {
                setTimeout(() => {
                    btnStartUpdate.style.pointerEvents = 'all';
                    btnStartUpdate.innerHTML = 'Buscar Actualizaciones';
                }, 3000);
            }
        });

        ipcRenderer.on('update-available', (event, version) => {
            updateStatusText.innerText = `¡Nueva versión encontrada: v${version}!`;
            btnStartUpdate.innerHTML = `<i class="fa-solid fa-download"></i> Descargar e Instalar v${version}`;
            btnStartUpdate.style.pointerEvents = 'all';
            btnStartUpdate.onclick = () => {
                ipcRenderer.send('download-update');
                btnStartUpdate.style.pointerEvents = 'none';
                btnStartUpdate.innerHTML = '<i class="fa-solid fa-spinner fa-spin"></i> Descargando...';
            };
            
            // También mostramos el icono verde en el menú lateral y el globo rojo
            btnUpdates.style.color = '#4CAF50';
            const badge = document.getElementById('update-badge');
            if (badge) badge.style.display = 'flex';
        });

        ipcRenderer.on('update-progress', (event, percent) => {
            updateProgressBar.style.width = `${percent}%`;
            updateStatusText.innerText = `Descargando: ${Math.floor(percent)}% completado`;
        });

        ipcRenderer.on('update-ready', () => {
            updateProgressBar.style.width = `100%`;
            updateStatusText.innerText = "¡Descarga finalizada! El launcher se reiniciará en 3 segundos...";
            btnStartUpdate.innerHTML = `<i class="fa-solid fa-box-open"></i> Reiniciando...`;
            
            setTimeout(() => {
                ipcRenderer.send('install-update');
            }, 3000);
        });
    }

    // --- ABRIR CARPETA DE MODS ---
    const btnOpenMods = document.getElementById('btn-open-mods-folder');
    if (btnOpenMods) {
        btnOpenMods.addEventListener('click', () => {
            try {
                const { shell } = require('electron');
                const path = require('path');
                let gameDir = localStorage.getItem('minecraft-dir');
                if (!gameDir || gameDir.includes('%appdata%')) {
                    const appData = process.env.APPDATA || (process.platform == 'darwin' ? process.env.HOME + '/Library/Preferences' : process.env.HOME + "/.local/share");
                    gameDir = path.join(appData, '.PendejosLaunchers');
                }
                const modsPath = path.join(gameDir, 'mods');
                
                // Intenta abrir, si no existe, Node.js lanzará error, idealmente usar fs.mkdirSync
                const fs = require('fs');
                if (!fs.existsSync(modsPath)) {
                    fs.mkdirSync(modsPath, { recursive: true });
                }
                
                shell.openPath(modsPath);
            } catch(e) {
                alert('No se pudo abrir la carpeta mods: ' + e);
            }
        });
    }

    // --- LÓGICA DE AJUSTES ---
    // Audio y Comportamiento
    const musicVolSlider = document.getElementById('music-volume');
    const musicMuteCheck = document.getElementById('music-mute');
    const hideLauncherCheck = document.getElementById('hide-launcher');

    if (musicVolSlider) {
        musicVolSlider.value = savedVol;
        musicVolSlider.addEventListener('input', (e) => {
            bgMusic.volume = e.target.value;
            localStorage.setItem('music-volume', e.target.value);
        });
    }

    if (musicMuteCheck) {
        musicMuteCheck.checked = isMuted;
        musicMuteCheck.addEventListener('change', (e) => {
            bgMusic.muted = e.target.checked;
            localStorage.setItem('music-mute', e.target.checked);
        });
    }

    if (hideLauncherCheck) {
        hideLauncherCheck.checked = localStorage.getItem('hide-launcher') === 'true';
        hideLauncherCheck.addEventListener('change', (e) => {
            localStorage.setItem('hide-launcher', e.target.checked);
        });
    }

    // Ping al servidor
    async function updateServerPlayers() {
        const countSpan = document.getElementById('server-players-count');
        if (!countSpan) return;
        
        const ip = 'niggas-fall.axenthost.me';
        
        try {
            const res = await fetch(`https://api.mcsrvstat.us/3/${ip}`);
            const data = await res.json();
            if (data.online) {
                countSpan.innerText = `${data.players.online} / ${data.players.max}`;
            } else {
                countSpan.innerText = 'Offline';
            }
        } catch(e) {
            countSpan.innerText = 'Error';
        }
    }
    
    // Llamar al inicio y cada minuto
    updateServerPlayers();
    setInterval(updateServerPlayers, 60000);

    // RAM
    const ramSlider = document.getElementById('ram-slider');
    const ramValue = document.getElementById('ram-value');
    const ramMaxLabel = document.getElementById('ram-max-label');
    if (ramSlider && ramValue) {
        // Detectar RAM total del sistema usando OS nativo de Node.js
        // Usamos Math.ceil porque Windows resta la RAM reservada para gráficos integrados (ej: 8GB instalados -> 7.4GB detectados)
        const os = require('os');
        const totalRAMGB = Math.ceil(os.totalmem() / (1024 * 1024 * 1024));
        
        // Ajustar el límite máximo del slider (Dejando 1GB libre para el SO por seguridad)
        const maxSliderRAM = Math.max(2, totalRAMGB - 1);
        ramSlider.max = maxSliderRAM;
        
        if (ramMaxLabel) {
            ramMaxLabel.textContent = `(Total en PC: ${totalRAMGB} GB)`;
        }
        const ramMaxEnd = document.getElementById('ram-max-end');
        if (ramMaxEnd) {
            ramMaxEnd.textContent = maxSliderRAM + ' GB';
        }

        const savedRam = localStorage.getItem('minecraft-ram') || '5';
        const safeRam = Math.min(parseInt(savedRam), maxSliderRAM);
        ramSlider.value = safeRam;
        ramValue.textContent = safeRam + ' GB';

        ramSlider.addEventListener('input', (e) => {
            ramValue.textContent = e.target.value + ' GB';
            localStorage.setItem('minecraft-ram', e.target.value);
        });
    }

    // Java y JVM
    const javaPath = document.getElementById('java-path');
    const btnBrowseJava = document.getElementById('btn-browse-java');
    const jvmArgs = document.getElementById('jvm-args');
    
    javaPath.value = localStorage.getItem('minecraft-java-path') || '';
    jvmArgs.value = localStorage.getItem('minecraft-jvm-args') || '';
    
    javaPath.addEventListener('change', e => localStorage.setItem('minecraft-java-path', e.target.value));
    jvmArgs.addEventListener('change', e => localStorage.setItem('minecraft-jvm-args', e.target.value));

    btnBrowseJava.addEventListener('click', async () => {
        try {
            const { ipcRenderer } = require('electron');
            const path = await ipcRenderer.invoke('dialog:openExe');
            if (path) {
                javaPath.value = path;
                localStorage.setItem('minecraft-java-path', path);
            }
        } catch(e) {}
    });

    // Pantalla
    const fsToggle = document.getElementById('fullscreen-toggle');
    const closeToggle = document.getElementById('close-launcher-toggle');
    const resW = document.getElementById('res-width');
    const resH = document.getElementById('res-height');

    let fsVal = localStorage.getItem('minecraft-fullscreen');
    if (fsVal === null) {
        fsVal = 'true';
        localStorage.setItem('minecraft-fullscreen', 'true');
    }
    if (fsToggle) {
        fsToggle.checked = fsVal === 'true';
        fsToggle.addEventListener('change', e => localStorage.setItem('minecraft-fullscreen', e.target.checked));
    }
    closeToggle.checked = localStorage.getItem('minecraft-close-launcher') !== 'false'; // true por defecto
    resW.value = localStorage.getItem('minecraft-res-w') || '1920';
    resH.value = localStorage.getItem('minecraft-res-h') || '1080';

    closeToggle.addEventListener('change', e => localStorage.setItem('minecraft-close-launcher', e.target.checked));
    resW.addEventListener('change', e => localStorage.setItem('minecraft-res-w', e.target.value));
    resH.addEventListener('change', e => localStorage.setItem('minecraft-res-h', e.target.value));

    // Directorio
    const gameDir = document.getElementById('game-dir');
    const btnBrowseDir = document.getElementById('btn-browse-dir');
    
    gameDir.value = localStorage.getItem('minecraft-dir') || '%appdata%\\.PendejosLaunchers';
    gameDir.addEventListener('change', e => localStorage.setItem('minecraft-dir', e.target.value));

    btnBrowseDir.addEventListener('click', async () => {
        try {
            const { ipcRenderer } = require('electron');
            const path = await ipcRenderer.invoke('dialog:openFolder');
            if (path) {
                gameDir.value = path;
                localStorage.setItem('minecraft-dir', path);
            }
        } catch(e) {}
    });

    // --- LÓGICA DEL VESTIDOR ---
    let skinViewer = null;

    let savedMsAccount = null;
    try {
        const rawAcc = localStorage.getItem('minecraft-account');
        if (rawAcc) savedMsAccount = JSON.parse(rawAcc);
    } catch(e) {}

    let defaultMinecraftUrl = (savedMsAccount && savedMsAccount.skinUrl)
        ? savedMsAccount.skinUrl
        : fallbackSteveTexture;
    let savedSkinUrl = localStorage.getItem('minecraft-skin-url') || defaultMinecraftUrl;
    
    // Actualizar la cara al iniciar
    updateSkinFace(savedSkinUrl);

    // Manejar subida de skins y carrusel
    const btnUpload = document.getElementById('btn-upload-skin');
    const carousel = document.getElementById('skin-carousel');
    const btnPrev = document.getElementById('btn-prev-skin');
    const btnNext = document.getElementById('btn-next-skin');

    // Cargar historial de skins
    let savedSkinsArray = [];
    try {
        const stored = localStorage.getItem('minecraft-saved-skins');
        if (stored) savedSkinsArray = JSON.parse(stored);
    } catch(e) {}

    function saveSkinsToStorage() {
        localStorage.setItem('minecraft-saved-skins', JSON.stringify(savedSkinsArray));
    }

    // Eventos para la skin principal (guardada o por defecto)
    const defaultSlot = document.querySelector('.skin-slot[data-url]');
    if (defaultSlot) {
        // En lugar de sobreescribir la por defecto con la seleccionada, dejamos la de Steve
        // como siempre disponible, a menos que no haya historial.
        defaultSlot.dataset.url = defaultMinecraftUrl;
        getSkinFaceUrl(defaultMinecraftUrl, (faceUrl) => {
            defaultSlot.querySelector('img').src = faceUrl;
        });
        
        if (savedSkinUrl === defaultMinecraftUrl) {
            defaultSlot.classList.add('active');
        }

        defaultSlot.addEventListener('click', () => {
            document.querySelectorAll('.skin-slot:not(.add-slot)').forEach(c => c.classList.remove('active'));
            defaultSlot.classList.add('active');
            localStorage.setItem('minecraft-skin-url', defaultSlot.dataset.url);
            updateSkinFace(defaultSlot.dataset.url);
            if (skinViewer) skinViewer.loadSkin(defaultSlot.dataset.url);
        });
    }

    function createSkinCard(url, isActive) {
        const newCard = document.createElement('div');
        newCard.className = 'skin-slot';
        if (isActive) newCard.classList.add('active');
        newCard.dataset.url = url;
        
        const imgEl = document.createElement('img');
        imgEl.alt = "Skin";
        newCard.appendChild(imgEl);
        
        // Usar la cara 2D para la miniatura
        getSkinFaceUrl(url, (faceUrl) => {
            imgEl.src = faceUrl;
        });
        
        const btnDelete = document.createElement('button');
        btnDelete.className = 'btn-delete-skin';
        btnDelete.innerHTML = '<i class="fa-solid fa-trash"></i>';
        btnDelete.title = "Borrar skin";
        btnDelete.addEventListener('click', (e) => {
            e.stopPropagation();
            newCard.remove();
            
            // Quitar del array
            savedSkinsArray = savedSkinsArray.filter(s => s !== url);
            saveSkinsToStorage();

            if (newCard.classList.contains('active') && defaultSlot) {
                defaultSlot.click();
            }
        });
        newCard.appendChild(btnDelete);

        newCard.addEventListener('click', () => {
            document.querySelectorAll('.skin-slot:not(.add-slot)').forEach(c => c.classList.remove('active'));
            newCard.classList.add('active');
            localStorage.setItem('minecraft-skin-url', url);
            updateSkinFace(url);
            if (skinViewer) skinViewer.loadSkin(url).catch(e => console.error(e));
        });

        carousel.insertBefore(newCard, btnUpload);
    }

    // Recrear las skins subidas al abrir el launcher
    savedSkinsArray.forEach(url => {
        if (url !== defaultMinecraftUrl && url !== fallbackSteveTexture) {
            createSkinCard(url, url === savedSkinUrl);
        }
    });

    // Si inició sesión con Microsoft, obtener su skin real de Mojang si aún no está guardada
    if (savedMsAccount && savedMsAccount.uuid && (!savedMsAccount.skinUrl || savedSkinUrl === fallbackSteveTexture)) {
        const { ipcRenderer } = require('electron');
        ipcRenderer.invoke('auth:get-mojang-skin', savedMsAccount.uuid).then((msSkinUrl) => {
            if (!msSkinUrl) return;
            savedMsAccount.skinUrl = msSkinUrl;
            localStorage.setItem('minecraft-account', JSON.stringify(savedMsAccount));
            defaultMinecraftUrl = msSkinUrl;

            if (defaultSlot) {
                defaultSlot.dataset.url = msSkinUrl;
                const slotImg = defaultSlot.querySelector('img');
                if (slotImg) {
                    getSkinFaceUrl(msSkinUrl, (faceUrl) => {
                        slotImg.src = faceUrl;
                    });
                }
            }

            const storedSkin = localStorage.getItem('minecraft-skin-url');
            if (!storedSkin || storedSkin === fallbackSteveTexture || storedSkin === msSkinUrl) {
                savedSkinUrl = msSkinUrl;
                localStorage.setItem('minecraft-skin-url', msSkinUrl);
                updateSkinFace(msSkinUrl);
                if (defaultSlot) {
                    document.querySelectorAll('.skin-slot:not(.add-slot)').forEach(c => c.classList.remove('active'));
                    defaultSlot.classList.add('active');
                }
                if (skinViewer) {
                    skinViewer.loadSkin(msSkinUrl).catch(() => {});
                }
            }
        }).catch(err => console.warn('No se pudo obtener la skin de Microsoft:', err));
    }

    const btnApplySkin = document.getElementById('btn-apply-skin');
    if (btnApplySkin) {
        btnApplySkin.addEventListener('click', async () => {
            const currentUrl = localStorage.getItem('minecraft-skin-url') || defaultMinecraftUrl;
            if (!currentUrl) return;

            btnApplySkin.style.pointerEvents = 'none';
            btnApplySkin.innerHTML = '<i class="fa-solid fa-spinner fa-spin"></i> Aplicando...';

            try {
                // Convertir la imagen a base64
                const res = await fetch(currentUrl);
                const blob = await res.blob();
                
                const reader = new FileReader();
                reader.readAsDataURL(blob);
                reader.onloadend = async () => {
                    const base64data = reader.result;
                    const username = localStorage.getItem('minecraft-username') || 'Steve';
                    
                    try {
                        const { ipcRenderer } = require('electron');
                        await ipcRenderer.invoke('github:upload-skin', username, base64data);
                        btnApplySkin.innerHTML = '<i class="fa-solid fa-check"></i> ¡Skin Aplicada!';
                        setTimeout(() => {
                            btnApplySkin.innerHTML = '<i class="fa-solid fa-cloud-arrow-up"></i> Aplicar';
                            btnApplySkin.style.pointerEvents = 'all';
                        }, 3000);
                    } catch(err) {
                        alert("Error al aplicar la skin: " + err.message);
                        btnApplySkin.innerHTML = '<i class="fa-solid fa-cloud-arrow-up"></i> Aplicar';
                        btnApplySkin.style.pointerEvents = 'all';
                    }
                }
            } catch(e) {
                alert("Error al leer la skin: " + e.message);
                btnApplySkin.innerHTML = '<i class="fa-solid fa-cloud-arrow-up"></i> Aplicar';
                btnApplySkin.style.pointerEvents = 'all';
            }
        });
    }

    btnUpload.addEventListener('click', async () => {
        try {
            const { ipcRenderer } = require('electron');
            const filePath = await ipcRenderer.invoke('dialog:openFile');
            
            if (filePath) {
                const url = 'file:///' + filePath.replace(/\\/g, '/');
                
                localStorage.setItem('minecraft-skin-url', url);
                updateSkinFace(url);

                if (skinViewer) {
                    skinViewer.loadSkin(url).catch(err => alert("Error cargando skin 3D: " + err));
                }

                document.querySelectorAll('.skin-slot:not(.add-slot)').forEach(c => c.classList.remove('active'));

                if (!savedSkinsArray.includes(url)) {
                    savedSkinsArray.push(url);
                    saveSkinsToStorage();
                    createSkinCard(url, true);
                } else {
                    // Si ya existe, buscarla y hacerla activa
                    document.querySelectorAll('.skin-slot:not(.add-slot)').forEach(c => {
                        if (c.dataset.url === url) c.classList.add('active');
                    });
                }
            }
        } catch (err) {
            alert('Error al abrir el archivo: ' + err.message);
        }
    });

    // Función para flechas de navegación
    function switchSkin(direction) {
        const slots = Array.from(document.querySelectorAll('.skin-slot:not(.add-slot)'));
        if (slots.length <= 1) return;
        
        let currentIndex = slots.findIndex(slot => slot.classList.contains('active'));
        if (currentIndex === -1) currentIndex = 0; // fallback
        slots[currentIndex].classList.remove('active');
        
        let newIndex = currentIndex + direction;
        if (newIndex < 0) newIndex = slots.length - 1;
        if (newIndex >= slots.length) newIndex = 0;
        
        slots[newIndex].classList.add('active');
        const newUrl = slots[newIndex].dataset.url;
        localStorage.setItem('minecraft-skin-url', newUrl);
        updateSkinFace(newUrl);
        if (skinViewer) skinViewer.loadSkin(newUrl);
    }

    btnPrev.addEventListener('click', () => switchSkin(-1));
    btnNext.addEventListener('click', () => switchSkin(1));

    // Inicializar SkinView3D
    try {
        if (typeof skinview3d !== 'undefined') {
            const canvas = document.getElementById('skin-viewer');
            skinViewer = new skinview3d.SkinViewer({
                canvas: canvas,
                width: 400,
                height: 500,
                skin: savedSkinUrl
            });
            skinViewer.loadSkin(savedSkinUrl).catch(() => {
                skinViewer.loadSkin(defaultMinecraftUrl).catch(() => {});
            });

            const control = skinview3d.createOrbitControls(skinViewer);
            control.enableRotate = true;
            control.enableZoom = true;
            control.enablePan = false;
        }
    } catch (e) {
        console.error("Error inicializando visor 3D:", e);
    }

    document.querySelectorAll('#btn-force-update-mods').forEach(btnForceUpdateMods => {
        btnForceUpdateMods.addEventListener('click', async () => {
            const confirmUpdate = confirm('¿Estás seguro de que quieres forzar la actualización de mods? Esto descargará y reemplazará todos tus mods y shaders actuales.');
            if (!confirmUpdate) return;

            const appData = process.env.APPDATA || (process.platform == 'darwin' ? process.env.HOME + '/Library/Preferences' : process.env.HOME + "/.local/share");
            let sharedDir = localStorage.getItem('minecraft-dir') || '%appdata%\\.PendejosLaunchers';
            if (sharedDir.includes('%appdata%')) sharedDir = sharedDir.replace('%appdata%', appData);
            const forgeRoot = require('path').join(sharedDir, 'forge');
            const modsDir = require('path').join(forgeRoot, 'mods');
            const shadersDir = require('path').join(forgeRoot, 'shaderpacks');
            const resourcepacksDir = require('path').join(forgeRoot, 'resourcepacks');
            const emotesDir = require('path').join(forgeRoot, 'emotes');
            const packMarker = require('path').join(forgeRoot, '.pack-version');
            const qsMarker = require('path').join(forgeRoot, '.quests-skills-version');
            const fs = require('fs');

            const origHtml = btnForceUpdateMods.innerHTML;
            btnForceUpdateMods.disabled = true;
            btnForceUpdateMods.innerHTML = '<i class="fa-solid fa-spinner fa-spin"></i> Borrando...';

            try {
                if (fs.existsSync(packMarker)) fs.unlinkSync(packMarker);
                if (fs.existsSync(qsMarker)) fs.unlinkSync(qsMarker);
                if (fs.existsSync(modsDir)) {
                    fs.readdirSync(modsDir).forEach(f => {
                        if (f.endsWith('.jar')) fs.unlinkSync(require('path').join(modsDir, f));
                    });
                }
                if (fs.existsSync(shadersDir)) {
                    fs.readdirSync(shadersDir).forEach(f => {
                        fs.rmSync(require('path').join(shadersDir, f), { recursive: true, force: true });
                    });
                }
                if (fs.existsSync(resourcepacksDir)) {
                    fs.readdirSync(resourcepacksDir).forEach(f => {
                        fs.rmSync(require('path').join(resourcepacksDir, f), { recursive: true, force: true });
                    });
                }
                if (fs.existsSync(emotesDir)) {
                    fs.readdirSync(emotesDir).forEach(f => {
                        fs.unlinkSync(require('path').join(emotesDir, f));
                    });
                }

                alert('¡Archivos antiguos borrados! Vuelve a la pestaña de INICIO y presiona JUGAR para descargar las nuevas versiones.');
                loadModsList();
            } catch (e) {
                alert('Error al borrar archivos: ' + e.message);
            }

            btnForceUpdateMods.disabled = false;
            btnForceUpdateMods.innerHTML = origHtml;
        });
    });

    // --- SECCIÓN RECUERDOS (ÁLBUM Y CAPTURAS) ---
    let recuerdosItems = [];
    let currentLightboxIndex = 0;

    function getRecuerdosDirs() {
        const appData = process.env.APPDATA || (process.platform == 'darwin' ? process.env.HOME + '/Library/Preferences' : process.env.HOME + "/.local/share");
        let sharedDir = localStorage.getItem('minecraft-dir') || '%appdata%\\.PendejosLaunchers';
        if (sharedDir.includes('%appdata%')) sharedDir = sharedDir.replace('%appdata%', appData);
        return {
            screenshotsDir: path.join(sharedDir, 'forge', 'screenshots'),
            recuerdosDir: path.join(sharedDir, 'recuerdos')
        };
    }

    function openLightbox(index) {
        const lightbox = document.getElementById('recuerdo-lightbox');
        const img = document.getElementById('lightbox-img');
        const caption = document.getElementById('lightbox-caption');
        if (!lightbox || !img || recuerdosItems.length === 0) return;

        currentLightboxIndex = (index + recuerdosItems.length) % recuerdosItems.length;
        const item = recuerdosItems[currentLightboxIndex];
        img.src = item.url;
        if (caption) caption.textContent = item.name;
        lightbox.style.display = 'flex';
    }

    function closeLightbox() {
        const lightbox = document.getElementById('recuerdo-lightbox');
        if (lightbox) lightbox.style.display = 'none';
    }

    function loadRecuerdos() {
        const grid = document.getElementById('recuerdos-grid');
        if (!grid) return;
        const fs = require('fs');
        const { screenshotsDir, recuerdosDir } = getRecuerdosDirs();
        const validExt = ['.png', '.jpg', '.jpeg', '.webp'];

        recuerdosItems = [];
        [recuerdosDir, screenshotsDir].forEach(dir => {
            if (fs.existsSync(dir)) {
                fs.readdirSync(dir).forEach(file => {
                    const ext = path.extname(file).toLowerCase();
                    if (validExt.includes(ext)) {
                        const fullPath = path.join(dir, file);
                        try {
                            const stat = fs.statSync(fullPath);
                            if (stat.isFile()) {
                                recuerdosItems.push({
                                    name: file,
                                    fullPath,
                                    url: 'file:///' + fullPath.replace(/\\/g, '/'),
                                    mtime: stat.mtimeMs
                                });
                            }
                        } catch (e) {}
                    }
                });
            }
        });

        recuerdosItems.sort((a, b) => b.mtime - a.mtime);

        if (recuerdosItems.length === 0) {
            grid.innerHTML = '<div style="grid-column: 1 / -1; text-align: center; padding: 50px 20px; color: var(--text-dim);"><i class="fa-solid fa-snowman" style="font-size: 3rem; color: #8be0ff; margin-bottom: 14px; display: block;"></i><p style="font-size: 1rem; margin-bottom: 6px; color: #ddd;">Aún no hay recuerdos guardados.</p><p style="font-size: 0.85rem;">Toma capturas dentro de Minecraft con <b>F2</b> o presiona <b>Agregar Recuerdo</b> para guardar tus momentos favoritos.</p></div>';
            return;
        }

        grid.innerHTML = '';
        recuerdosItems.forEach((item, idx) => {
            const card = document.createElement('div');
            card.className = 'recuerdo-card';

            const img = document.createElement('img');
            img.className = 'recuerdo-thumb';
            img.src = item.url;
            img.alt = item.name;
            img.loading = 'lazy';

            const meta = document.createElement('div');
            meta.className = 'recuerdo-meta';

            const label = document.createElement('span');
            label.className = 'recuerdo-name';
            label.textContent = item.name;
            label.title = item.name;

            const delBtn = document.createElement('button');
            delBtn.className = 'recuerdo-delete';
            delBtn.innerHTML = '<i class="fa-solid fa-trash"></i>';
            delBtn.title = 'Eliminar recuerdo';
            delBtn.addEventListener('click', (e) => {
                e.stopPropagation();
                if (confirm(`¿Eliminar "${item.name}"?`)) {
                    try {
                        fs.unlinkSync(item.fullPath);
                        loadRecuerdos();
                    } catch (err) {
                        alert('No se pudo eliminar: ' + err.message);
                    }
                }
            });

            meta.appendChild(label);
            meta.appendChild(delBtn);
            card.appendChild(img);
            card.appendChild(meta);
            card.addEventListener('click', () => openLightbox(idx));
            grid.appendChild(card);
        });
    }

    let activeRecuerdosTab = 'feed';
    let recuerdosPosts = [];

    function formatRelativeTime(ts) {
        if (!ts) return '';
        const diffSec = Math.floor((Date.now() - ts) / 1000);
        if (diffSec < 60) return 'Hace un momento';
        const diffMin = Math.floor(diffSec / 60);
        if (diffMin < 60) return `Hace ${diffMin} min`;
        const diffHr = Math.floor(diffMin / 60);
        if (diffHr < 24) return `Hace ${diffHr} h`;
        const diffDay = Math.floor(diffHr / 24);
        if (diffDay < 7) return `Hace ${diffDay} d`;
        return new Date(ts).toLocaleDateString('es-MX', { day: '2-digit', month: 'short' });
    }

    function loadActiveRecuerdosTab() {
        const feedEl = document.getElementById('recuerdos-feed');
        const gridEl = document.getElementById('recuerdos-grid');
        const tabFeed = document.getElementById('tab-recuerdos-feed');
        const tabLocal = document.getElementById('tab-recuerdos-local');

        if (activeRecuerdosTab === 'feed') {
            if (feedEl) feedEl.style.display = 'flex';
            if (gridEl) gridEl.style.display = 'none';
            if (tabFeed) tabFeed.classList.add('active');
            if (tabLocal) tabLocal.classList.remove('active');
            loadRecuerdosFeed();
        } else {
            if (feedEl) feedEl.style.display = 'none';
            if (gridEl) gridEl.style.display = 'grid';
            if (tabFeed) tabFeed.classList.remove('active');
            if (tabLocal) tabLocal.classList.add('active');
            loadRecuerdos();
        }
    }

    async function loadRecuerdosFeed() {
        const feedEl = document.getElementById('recuerdos-feed');
        if (!feedEl) return;
        feedEl.innerHTML = '<div style="text-align:center; padding: 40px 20px; color: var(--text-dim);"><i class="fa-solid fa-spinner fa-spin" style="font-size: 1.8rem; margin-bottom: 10px; display:block;"></i>Cargando publicaciones...</div>';

        try {
            recuerdosPosts = await ipcRenderer.invoke('recuerdos:list-posts');
            if (!recuerdosPosts || recuerdosPosts.length === 0) {
                feedEl.innerHTML = '<div style="text-align: center; padding: 50px 20px; color: var(--text-dim);"><i class="fa-solid fa-camera-retro" style="font-size: 3rem; color: #4cc9f0; margin-bottom: 14px; display: block;"></i><p style="font-size: 1rem; margin-bottom: 6px; color: #ddd;">Aún no hay publicaciones en Recuerdos.</p><p style="font-size: 0.85rem;">Presiona <b>F8</b> dentro de Minecraft para tomar una foto o grabar un video de 10s y subirlo aquí.</p></div>';
                return;
            }
            feedEl.innerHTML = '';
            recuerdosPosts.forEach(post => {
                feedEl.appendChild(renderInstagramPost(post));
            });
        } catch (err) {
            feedEl.innerHTML = `<div style="text-align:center; padding: 40px 20px; color: #ff6b6b;">No se pudo cargar el feed: ${err.message}</div>`;
        }
    }

    function renderInstagramPost(post) {
        const currentUser = localStorage.getItem('minecraft-username') || 'Superviviente';
        const likes = Array.isArray(post.likes) ? post.likes : [];
        const comments = Array.isArray(post.comments) ? post.comments : [];
        const isLiked = likes.includes(currentUser);

        const card = document.createElement('div');
        card.className = 'insta-post';

        // Header
        const header = document.createElement('div');
        header.className = 'insta-header';

        const userWrap = document.createElement('div');
        userWrap.className = 'insta-user';

        const avatar = document.createElement('img');
        avatar.className = 'insta-avatar';
        avatar.src = `https://mc-heads.net/avatar/${encodeURIComponent(post.author || 'Steve')}/36`;
        avatar.alt = post.author || 'Jugador';
        avatar.onerror = () => { avatar.src = 'https://mc-heads.net/avatar/Steve/36'; };

        const userMeta = document.createElement('div');
        const authorEl = document.createElement('div');
        authorEl.className = 'insta-author';
        authorEl.textContent = post.author || 'Jugador';
        const timeEl = document.createElement('div');
        timeEl.className = 'insta-time';
        timeEl.textContent = formatRelativeTime(post.createdAt);
        userMeta.appendChild(authorEl);
        userMeta.appendChild(timeEl);

        userWrap.appendChild(avatar);
        userWrap.appendChild(userMeta);

        const badge = document.createElement('span');
        badge.className = `insta-badge ${post.type === 'video' ? 'video' : 'photo'}`;
        badge.innerHTML = post.type === 'video'
            ? '<i class="fa-solid fa-video"></i> Clip 10s'
            : '<i class="fa-solid fa-camera"></i> Foto';

        header.appendChild(userWrap);
        header.appendChild(badge);
        card.appendChild(header);

        // Media
        const mediaWrap = document.createElement('div');
        mediaWrap.className = 'insta-media-wrap';
        if (post.type === 'video') {
            const video = document.createElement('video');
            video.className = 'insta-video';
            video.src = post.mediaUrl;
            video.controls = true;
            video.playsInline = true;
            video.preload = 'metadata';
            mediaWrap.appendChild(video);
        } else {
            const img = document.createElement('img');
            img.className = 'insta-img';
            img.src = post.mediaUrl;
            img.alt = post.caption || 'Recuerdo';
            img.loading = 'lazy';
            img.addEventListener('click', () => {
                const lightbox = document.getElementById('recuerdo-lightbox');
                const lImg = document.getElementById('lightbox-img');
                const lCap = document.getElementById('lightbox-caption');
                if (lightbox && lImg) {
                    lImg.src = post.mediaUrl;
                    if (lCap) lCap.textContent = `${post.author}: ${post.caption || ''}`;
                    lightbox.style.display = 'flex';
                }
            });
            mediaWrap.appendChild(img);
        }
        card.appendChild(mediaWrap);

        // Actions
        const actions = document.createElement('div');
        actions.className = 'insta-actions';

        const likeBtn = document.createElement('button');
        likeBtn.className = `insta-action-btn ${isLiked ? 'liked' : ''}`;
        likeBtn.innerHTML = `<i class="${isLiked ? 'fa-solid' : 'fa-regular'} fa-heart"></i>`;
        likeBtn.title = 'Me gusta';

        const commentFocusBtn = document.createElement('button');
        commentFocusBtn.className = 'insta-action-btn';
        commentFocusBtn.innerHTML = `<i class="fa-regular fa-comment"></i> <span class="insta-action-count">${comments.length}</span>`;
        commentFocusBtn.title = 'Comentar';

        actions.appendChild(likeBtn);
        actions.appendChild(commentFocusBtn);
        card.appendChild(actions);

        // Likes summary
        const likesSummary = document.createElement('div');
        likesSummary.className = 'insta-likes-summary';
        const updateLikesUi = (likesArr, liked) => {
            likeBtn.className = `insta-action-btn ${liked ? 'liked' : ''}`;
            likeBtn.innerHTML = `<i class="${liked ? 'fa-solid' : 'fa-regular'} fa-heart"></i>`;
            likesSummary.textContent = likesArr.length === 1
                ? '1 Me gusta'
                : `${likesArr.length} Me gusta`;
        };
        updateLikesUi(likes, isLiked);
        card.appendChild(likesSummary);

        // Caption
        if (post.caption && post.caption.trim() !== '') {
            const cap = document.createElement('div');
            cap.className = 'insta-caption';
            const strong = document.createElement('strong');
            strong.textContent = post.author || 'Jugador';
            const span = document.createElement('span');
            span.textContent = post.caption;
            cap.appendChild(strong);
            cap.appendChild(span);
            card.appendChild(cap);
        }

        // Comments list
        const commentsList = document.createElement('div');
        commentsList.className = 'insta-comments';
        const renderComments = (arr) => {
            commentsList.innerHTML = '';
            if (!arr || arr.length === 0) {
                commentsList.style.display = 'none';
                return;
            }
            commentsList.style.display = 'flex';
            arr.forEach(c => {
                const row = document.createElement('div');
                row.className = 'insta-comment';
                const u = document.createElement('strong');
                u.textContent = c.author || 'Jugador';
                const t = document.createElement('span');
                t.textContent = c.text || '';
                const tm = document.createElement('span');
                tm.className = 'insta-comment-time';
                tm.textContent = formatRelativeTime(c.createdAt);
                row.appendChild(u);
                row.appendChild(t);
                row.appendChild(tm);
                commentsList.appendChild(row);
            });
            commentFocusBtn.innerHTML = `<i class="fa-regular fa-comment"></i> <span class="insta-action-count">${arr.length}</span>`;
        };
        renderComments(comments);
        card.appendChild(commentsList);

        // Comment form
        const form = document.createElement('form');
        form.className = 'insta-comment-form';
        const input = document.createElement('input');
        input.className = 'insta-comment-input';
        input.type = 'text';
        input.placeholder = 'Agrega un comentario...';
        input.maxLength = 300;
        const submit = document.createElement('button');
        submit.className = 'insta-comment-submit';
        submit.type = 'submit';
        submit.textContent = 'Publicar';
        form.appendChild(input);
        form.appendChild(submit);
        card.appendChild(form);

        commentFocusBtn.addEventListener('click', () => input.focus());

        likeBtn.addEventListener('click', async () => {
            if (likeBtn.disabled) return;
            likeBtn.disabled = true;
            try {
                const updated = await ipcRenderer.invoke('recuerdos:toggle-like', {
                    postId: post.id,
                    username: currentUser
                });
                const updatedLikes = Array.isArray(updated.likes) ? updated.likes : [];
                updateLikesUi(updatedLikes, updatedLikes.includes(currentUser));
            } catch (err) {
                alert('No se pudo actualizar el Me gusta: ' + err.message);
            } finally {
                likeBtn.disabled = false;
            }
        });

        form.addEventListener('submit', async (e) => {
            e.preventDefault();
            const text = input.value.trim();
            if (!text) return;
            submit.disabled = true;
            input.disabled = true;
            try {
                const updated = await ipcRenderer.invoke('recuerdos:add-comment', {
                    postId: post.id,
                    author: currentUser,
                    text
                });
                input.value = '';
                renderComments(updated.comments || []);
            } catch (err) {
                alert('No se pudo publicar el comentario: ' + err.message);
            } finally {
                submit.disabled = false;
                input.disabled = false;
                input.focus();
            }
        });

        return card;
    }

    const btnRefreshRecuerdos = document.getElementById('btn-refresh-recuerdos');
    if (btnRefreshRecuerdos) {
        btnRefreshRecuerdos.addEventListener('click', () => loadRecuerdosFeed());
    }

    const btnOpenRecuerdos = document.getElementById('btn-open-recuerdos');
    if (btnOpenRecuerdos) {
        btnOpenRecuerdos.addEventListener('click', () => {
            try {
                const { shell } = require('electron');
                const fs = require('fs');
                const { screenshotsDir, recuerdosDir } = getRecuerdosDirs();
                const target = fs.existsSync(screenshotsDir) ? screenshotsDir : recuerdosDir;
                if (!fs.existsSync(target)) fs.mkdirSync(target, { recursive: true });
                shell.openPath(target);
            } catch (e) {
                alert('No se pudo abrir la carpeta: ' + e.message);
            }
        });
    }

    const lightboxClose = document.getElementById('lightbox-close');
    const lightboxPrev = document.getElementById('lightbox-prev');
    const lightboxNext = document.getElementById('lightbox-next');
    const lightboxEl = document.getElementById('recuerdo-lightbox');
    if (lightboxClose) lightboxClose.addEventListener('click', closeLightbox);
    if (lightboxPrev) lightboxPrev.addEventListener('click', () => openLightbox(currentLightboxIndex - 1));
    if (lightboxNext) lightboxNext.addEventListener('click', () => openLightbox(currentLightboxIndex + 1));
    if (lightboxEl) {
        lightboxEl.addEventListener('click', (e) => {
            if (e.target === lightboxEl) closeLightbox();
        });
    }
    document.addEventListener('keydown', (e) => {
        if (lightboxEl && lightboxEl.style.display === 'flex') {
            if (e.key === 'Escape') closeLightbox();
            if (e.key === 'ArrowLeft') openLightbox(currentLightboxIndex - 1);
            if (e.key === 'ArrowRight') openLightbox(currentLightboxIndex + 1);
        }
    });

    // --- ADORNOS NAVIDEÑOS (COPOS VARIADOS EN ZONA SUPERIOR) ---
    const snowContainer = document.getElementById('snow-container');
    if (snowContainer) {
        const glyphs = ['❄', '❅', '❆', '✦', '•'];
        const count = 24;
        for (let i = 0; i < count; i++) {
            const flake = document.createElement('span');
            const isDot = i % 3 === 0;
            const swayClass = i % 2 === 0 ? 'sway-a' : 'sway-b';
            flake.className = `snowflake ${isDot ? 'dot' : ''} ${swayClass}`.trim();

            const leftPos = (i * 4.3 + ((i * 7) % 5)) % 98;
            const duration = 5.5 + ((i * 1.7) % 6.5);
            const delay = -((i * 1.13) % 10);

            if (isDot) {
                const px = 4 + (i % 5) * 1.6;
                flake.style.width = `${px}px`;
                flake.style.height = `${px}px`;
                flake.style.filter = i % 6 === 0 ? 'blur(1.2px)' : 'none';
            } else {
                flake.textContent = glyphs[(i * 3) % glyphs.length];
                flake.style.fontSize = `${8 + ((i * 5) % 9)}px`;
                flake.style.filter = i % 4 === 1 ? 'blur(0.6px)' : 'none';
            }

            flake.style.left = `${leftPos}%`;
            flake.style.opacity = `${0.25 + ((i * 3) % 5) * 0.11}`;
            flake.style.animationDuration = `${duration}s`;
            flake.style.animationDelay = `${delay}s`;
            snowContainer.appendChild(flake);
        }
    }

});
