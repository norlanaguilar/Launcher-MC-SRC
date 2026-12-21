const { app, BrowserWindow, ipcMain } = require('electron');
const path = require('path');

let splashWindow;
let mainWindow;

function createSplashWindow() {
  splashWindow = new BrowserWindow({
    width: 800,
    height: 450,
    title: "Launcher MC",
    transparent: true,
    frame: false,
    show: false,
    alwaysOnTop: true,
    resizable: false,
    icon: path.join(__dirname, '../resources/icon.png'),
    webPreferences: {
      nodeIntegration: true,
      contextIsolation: false,
      webSecurity: false
    }
  });

  splashWindow.loadFile(path.join(__dirname, 'splash.html'));

  splashWindow.once('ready-to-show', () => {
    splashWindow.show();
  });
}

function createMainWindow() {
  mainWindow = new BrowserWindow({
    width: 1024,
    height: 680,
    title: "Launcher MC",
    frame: true,
    show: false,
    resizable: false,
    icon: path.join(__dirname, '../resources/icon.png'),
    webPreferences: {
      nodeIntegration: true,
      contextIsolation: false,
      webSecurity: false
    }
  });

  mainWindow.setMenuBarVisibility(false);
  mainWindow.loadFile(path.join(__dirname, 'login.html'));

  mainWindow.once('ready-to-show', () => {
    if (splashWindow && !splashWindow.isDestroyed()) {
      splashWindow.close();
    }
    mainWindow.show();
  });
}

app.whenReady().then(() => {
  createSplashWindow();

  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) {
      createSplashWindow();
    }
  });
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') {
    app.quit();
  }
});

ipcMain.on('splash-finished', () => {
  createMainWindow();
});

ipcMain.on('login-success', (event, username) => {
  if (mainWindow) {
    mainWindow.loadFile(path.join(__dirname, 'dashboard.html'));
  }
});

ipcMain.on('hide-main-window', () => {
  if (mainWindow) mainWindow.hide();
});

ipcMain.on('show-main-window', () => {
  if (mainWindow) mainWindow.show();
});

// --- SISTEMA DE ACTUALIZACIONES ---
const { autoUpdater } = require('electron-updater');
autoUpdater.autoDownload = false;

ipcMain.on('check-for-updates', (event) => {
    event.sender.send('update-message', 'Buscando actualizaciones...');
    autoUpdater.checkForUpdates().catch(err => {
        event.sender.send('update-message', 'Error: ' + err.message);
    });
});

ipcMain.on('download-update', (event) => {
    event.sender.send('update-message', 'Descargando actualización...');
    autoUpdater.downloadUpdate();
});

ipcMain.on('install-update', () => {
    autoUpdater.quitAndInstall();
});

autoUpdater.on('update-available', (info) => {
    if (mainWindow) mainWindow.webContents.send('update-available', info.version);
});

autoUpdater.on('update-not-available', () => {
    if (mainWindow) mainWindow.webContents.send('update-message', 'Tienes la última versión.');
});

autoUpdater.on('download-progress', (progressObj) => {
    if (mainWindow) mainWindow.webContents.send('update-progress', progressObj.percent);
});

autoUpdater.on('update-downloaded', () => {
    if (mainWindow) mainWindow.webContents.send('update-ready');
});

const { dialog, net } = require('electron');

ipcMain.handle('app:get-version', () => app.getVersion());

ipcMain.handle('github:upload-skin', async (event, username, base64Data) => {
  const token = process.env.GITHUB_SKIN_TOKEN || '';
  const owner = 'norlanaguilar';
  const repo = 'Launcher-MC-SRC';
  const path = `skins/${username}.png`;
  const url = `https://api.github.com/repos/${owner}/${repo}/contents/${path}`;

  try {
      // 1. Obtener el archivo actual (si existe) para tener el SHA
      let sha = null;
      const getRes = await fetch(url, {
          headers: { 
              'Authorization': `Bearer ${token}`, 
              'User-Agent': 'Launcher-MC' 
          }
      });
      
      if (getRes.ok) {
          const getData = await getRes.json();
          sha = getData.sha;
      }

      // 2. Subir o actualizar el archivo
      // base64Data viene como "data:image/png;base64,iVBORw0KGgo..." 
      // y la API de GitHub necesita solo la cadena en base64 pura.
      const pureBase64 = base64Data.replace(/^data:image\/png;base64,/, "");

      const body = {
          message: `Actualizando skin para el usuario ${username}`,
          content: pureBase64,
          branch: 'main'
      };
      if (sha) body.sha = sha;

      const putRes = await fetch(url, {
          method: 'PUT',
          headers: {
              'Authorization': `Bearer ${token}`,
              'Content-Type': 'application/json',
              'User-Agent': 'Launcher-MC'
          },
          body: JSON.stringify(body)
      });

      if (!putRes.ok) {
          const err = await putRes.text();
          throw new Error('Error en API de GitHub: ' + err);
      }

      return true;
  } catch (error) {
      console.error('Error al subir la skin:', error);
      throw error;
  }
});

ipcMain.handle('dialog:openFile', async () => {
  const { canceled, filePaths } = await dialog.showOpenDialog(mainWindow, {
    title: 'Selecciona tu Skin (PNG)',
    properties: ['openFile'],
    filters: [{ name: 'Skins de Minecraft', extensions: ['png'] }]
  });
  return canceled ? null : filePaths[0];
});

ipcMain.handle('dialog:openFolder', async () => {
  const { canceled, filePaths } = await dialog.showOpenDialog(mainWindow, {
    title: 'Selecciona el directorio del juego',
    properties: ['openDirectory']
  });
  return canceled ? null : filePaths[0];
});

ipcMain.handle('dialog:openExe', async () => {
  const { canceled, filePaths } = await dialog.showOpenDialog(mainWindow, {
    title: 'Selecciona el ejecutable de Java',
    properties: ['openFile'],
    filters: [{ name: 'Ejecutable', extensions: ['exe'] }]
  });
  return canceled ? null : filePaths[0];
});

ipcMain.handle('dialog:openImages', async () => {
  const { canceled, filePaths } = await dialog.showOpenDialog(mainWindow, {
    title: 'Selecciona fotos o videos para Recuerdos',
    properties: ['openFile', 'multiSelections'],
    filters: [{ name: 'Fotos y Videos', extensions: ['png', 'jpg', 'jpeg', 'webp', 'mp4', 'webm'] }]
  });
  return canceled ? [] : filePaths;
});

// --- RECUERDOS (FEED TIPO INSTAGRAM EN SUPABASE) ---
const SUPABASE_URL = 'https://vqgfhssumzuxukwbhiop.supabase.co';
const SUPABASE_KEY = 'eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InZxZ2Zoc3N1bXp1eHVrd2JoaW9wIiwicm9sZSI6ImFub24iLCJpYXQiOjE3NjU2NTczMTUsImV4cCI6MjA4MTIzMzMxNX0.AkEa_NVtOrUaFIaD8CnSL18DO8G2kGfngUr8KIVAj2E';

async function sbFetch(pathAndQuery, options = {}) {
  const res = await fetch(`${SUPABASE_URL}${pathAndQuery}`, {
    ...options,
    headers: {
      'apikey': SUPABASE_KEY,
      'Authorization': `Bearer ${SUPABASE_KEY}`,
      ...(options.headers || {})
    }
  });
  return res;
}

function mapSupabasePost(row) {
  return {
    id: row.id,
    author: row.author,
    uuid: row.uuid || '',
    type: row.type,
    mediaUrl: row.media_url,
    caption: row.caption || '',
    createdAt: row.created_at ? new Date(row.created_at).getTime() : Date.now(),
    likes: Array.isArray(row.recuerdos_likes) ? row.recuerdos_likes.map(l => l.username) : [],
    comments: Array.isArray(row.recuerdos_comments)
      ? row.recuerdos_comments
          .map(c => ({
            author: c.author,
            text: c.text,
            createdAt: c.created_at ? new Date(c.created_at).getTime() : Date.now()
          }))
          .sort((a, b) => a.createdAt - b.createdAt)
      : []
  };
}

async function fetchSinglePost(postId) {
  const res = await sbFetch(
    `/rest/v1/recuerdos_posts?id=eq.${encodeURIComponent(postId)}&select=*,recuerdos_likes(username),recuerdos_comments(author,text,created_at)`
  );
  if (!res.ok) throw new Error(`Supabase ${res.status}: ${await res.text()}`);
  const rows = await res.json();
  if (!rows || rows.length === 0) throw new Error('Publicación no encontrada');
  return mapSupabasePost(rows[0]);
}

ipcMain.handle('recuerdos:list-posts', async () => {
  try {
    const res = await sbFetch(
      '/rest/v1/recuerdos_posts?select=*,recuerdos_likes(username),recuerdos_comments(author,text,created_at)&order=created_at.desc'
    );
    if (!res.ok) throw new Error(`Supabase ${res.status}: ${await res.text()}`);
    const rows = await res.json();
    return Array.isArray(rows) ? rows.map(mapSupabasePost) : [];
  } catch (e) {
    console.error('Error listando recuerdos:', e);
    throw e;
  }
});

ipcMain.handle('recuerdos:toggle-like', async (_event, { postId, username }) => {
  const checkRes = await sbFetch(
    `/rest/v1/recuerdos_likes?post_id=eq.${encodeURIComponent(postId)}&username=eq.${encodeURIComponent(username)}&select=id`
  );
  if (!checkRes.ok) throw new Error(`Supabase ${checkRes.status}`);
  const existing = await checkRes.json();

  if (Array.isArray(existing) && existing.length > 0) {
    const delRes = await sbFetch(
      `/rest/v1/recuerdos_likes?post_id=eq.${encodeURIComponent(postId)}&username=eq.${encodeURIComponent(username)}`,
      { method: 'DELETE' }
    );
    if (!delRes.ok) throw new Error(`Error quitando like (${delRes.status})`);
  } else {
    const insRes = await sbFetch('/rest/v1/recuerdos_likes', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'Prefer': 'return=minimal' },
      body: JSON.stringify({ post_id: postId, username })
    });
    if (!insRes.ok) throw new Error(`Error dando like (${insRes.status})`);
  }

  return await fetchSinglePost(postId);
});

ipcMain.handle('recuerdos:add-comment', async (_event, { postId, author, text }) => {
  const cleanText = String(text || '').trim();
  if (!cleanText) throw new Error('El comentario está vacío');

  const insRes = await sbFetch('/rest/v1/recuerdos_comments', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'Prefer': 'return=minimal' },
    body: JSON.stringify({ post_id: postId, author, text: cleanText.slice(0, 300) })
  });
  if (!insRes.ok) throw new Error(`Error comentando (${insRes.status}): ${await insRes.text()}`);

  return await fetchSinglePost(postId);
});

ipcMain.handle('recuerdos:upload-local', async (_event, { filePath, author, caption }) => {
  const fs = require('fs');
  const ext = path.extname(filePath).toLowerCase().replace('.', '') || 'png';
  const isVideo = ['mp4', 'webm'].includes(ext);
  const now = Date.now();
  const safeAuthor = String(author || 'Jugador').replace(/[^a-zA-Z0-9_-]/g, '_');
  const postId = `${now}_${safeAuthor}`;
  const objectName = `${postId}.${ext}`;
  const contentType = isVideo ? `video/${ext}` : `image/${ext === 'jpg' ? 'jpeg' : ext}`;

  const fileBuf = fs.readFileSync(filePath);
  const upRes = await sbFetch(`/storage/v1/object/recuerdos/${objectName}`, {
    method: 'POST',
    headers: { 'Content-Type': contentType, 'x-upsert': 'true' },
    body: fileBuf
  });
  if (!upRes.ok) throw new Error(`Error subiendo archivo (${upRes.status}): ${await upRes.text()}`);

  const mediaUrl = `${SUPABASE_URL}/storage/v1/object/public/recuerdos/${objectName}`;
  const insRes = await sbFetch('/rest/v1/recuerdos_posts', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'Prefer': 'return=minimal' },
    body: JSON.stringify({
      id: postId,
      author,
      uuid: '',
      type: isVideo ? 'video' : 'photo',
      media_url: mediaUrl,
      caption: String(caption || '').trim()
    })
  });
  if (!insRes.ok) throw new Error(`Error guardando recuerdo (${insRes.status}): ${await insRes.text()}`);

  return await fetchSinglePost(postId);
});

// --- INTEGRACIÓN FORGE 1.20.1 ---
const ForgeManager = require('./forge-manager');

ipcMain.handle('forge:check-installed', (event, sharedDir) => {
  return ForgeManager.checkInstalled(sharedDir);
});

ipcMain.handle('forge:install', async (event, javaPath, sharedDir) => {
  return await ForgeManager.install(javaPath, sharedDir,
    (msg) => event.sender.send('forge:log', msg),
    (status, percent) => event.sender.send('forge:progress', { status, percent })
  );
});

ipcMain.handle('forge:launch', async (event, javaPath, sharedDir, gameDir, customArgs, auth, memory) => {
  return await ForgeManager.launch(javaPath, sharedDir, gameDir, customArgs, auth, memory,
    (msg) => event.sender.send('forge:log', msg)
  );
});

ipcMain.handle('forge:download-zip', async (event, url, destDir) => {
  return await ForgeManager.downloadAndExtractZip(url, destDir,
    (percent) => event.sender.send('forge:progress', { status: 'Descargando ZIP...', percent }),
    (msg) => event.sender.send('forge:log', msg)
  );
});

// --- MICROSOFT AUTH ---
async function fetchMojangSkinUrl(uuid) {
    if (!uuid) return null;
    try {
        const cleanUuid = String(uuid).replace(/-/g, '');
        const res = await fetch(`https://sessionserver.mojang.com/session/minecraft/profile/${cleanUuid}`);
        if (!res.ok) return null;
        const data = await res.json();
        const texProp = Array.isArray(data.properties)
            ? data.properties.find(p => p.name === 'textures')
            : null;
        if (!texProp || !texProp.value) return null;
        const decoded = JSON.parse(Buffer.from(texProp.value, 'base64').toString('utf8'));
        const skinUrl = decoded?.textures?.SKIN?.url;
        return skinUrl ? skinUrl.replace(/^http:\/\//i, 'https://') : null;
    } catch (e) {
        console.error('Error fetching Mojang skin:', e);
        return null;
    }
}

ipcMain.handle('auth:get-mojang-skin', async (_event, uuid) => {
    return await fetchMojangSkinUrl(uuid);
});

ipcMain.handle('auth:microsoft', async () => {
    try {
        const msmc = require("msmc");
        const authManager = new msmc.Auth("select_account");
        const xboxManager = await authManager.launch("electron");
        const token = await xboxManager.getMinecraft();
        // Keep MSMC's refresh token and expiration metadata with the launcher account.
        const mclcData = token.mclc(true);
        const activeSkin = token.profile?.skins?.find(s => s.state === 'ACTIVE') || token.profile?.skins?.[0];
        let skinUrl = activeSkin?.url ? activeSkin.url.replace(/^http:\/\//i, 'https://') : null;
        if (!skinUrl && mclcData?.uuid) {
            skinUrl = await fetchMojangSkinUrl(mclcData.uuid);
        }
        return { ...mclcData, skinUrl };
    } catch (e) {
        console.error("Microsoft auth error:", e);
        return null;
    }
});

ipcMain.handle('auth:refresh-minecraft-account', async (_event, account) => {
    if (!account?.user_properties || !account?.meta?.refresh) {
        throw new Error('La sesión Microsoft guardada no tiene token de renovación. Cierra sesión en el launcher e inicia sesión con Microsoft otra vez.');
    }

    try {
        const msmc = require('msmc');
        const authManager = new msmc.Auth('select_account');
        // Refresh the Microsoft/Xbox chain first, then request a new Minecraft access token.
        const xboxManager = await authManager.refresh(account.meta.refresh);
        const token = await xboxManager.getMinecraft();
        const refreshedAccount = token.mclc(true);
        const activeSkin = token.profile?.skins?.find(s => s.state === 'ACTIVE') || token.profile?.skins?.[0];
        let skinUrl = activeSkin?.url ? activeSkin.url.replace(/^http:\/\//i, 'https://') : null;
        if (!skinUrl && refreshedAccount.uuid) skinUrl = await fetchMojangSkinUrl(refreshedAccount.uuid);
        return { ...refreshedAccount, skinUrl };
    } catch (error) {
        console.error('Microsoft token refresh failed:', error?.message || error);
        throw new Error('No se pudo renovar la sesión Microsoft. Cierra sesión en el launcher e inicia sesión con Microsoft otra vez.');
    }
});

// --- SFTP STATS FETCH ---
ipcMain.handle('server:stats', async (event, uuid) => {
    try {
        const Client = require('ssh2-sftp-client');
        const sftp = new Client();
        
        await sftp.connect({
            host: 'niggas-fall.axenthost.me',
            port: 15022,
            username: '9587a8e6-e802-40db-a45d-015063fcc5c9.8a4dea96',
            password: 'ZVvF!avHqNZFMflX',
            readyTimeout: 10000
        });

        // Search for the stats file. The path depends on where the world is located.
        // Assuming the world is in /world folder
        const statsPath = `/world/stats/${uuid}.json`;
        
        let statsData = null;
        try {
            const buffer = await sftp.get(statsPath);
            statsData = JSON.parse(buffer.toString('utf8'));
        } catch (e) {
            console.error("No se pudo encontrar o leer el archivo de estadísticas para el UUID:", uuid);
        }

        await sftp.end();
        return statsData;
    } catch (e) {
        console.error("Error conectando por SFTP:", e);
        return null;
    }
});
