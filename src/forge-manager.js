const fs = require('fs');
const path = require('path');
const https = require('https');
const { spawn, execFileSync } = require('child_process');

class ForgeManager {
    static MC_VERSION = '1.20.1';
    static FORGE_VERSION = '47.4.28';
    static FORGE_FULL_VERSION = `${this.MC_VERSION}-forge-${this.FORGE_VERSION}`;
    static INSTALLER_URL = `https://maven.minecraftforge.net/net/minecraftforge/forge/${this.MC_VERSION}-${this.FORGE_VERSION}/forge-${this.MC_VERSION}-${this.FORGE_VERSION}-installer.jar`;

    static downloadFile(url, dest, onProgress) {
        return new Promise((resolve, reject) => {
            const req = https.get(url, (response) => {
                if ([301, 302, 303, 307, 308].includes(response.statusCode)) {
                    return this.downloadFile(response.headers.location, dest, onProgress).then(resolve).catch(reject);
                }

                if (response.statusCode !== 200) {
                    return reject(new Error(`Failed to get '${url}' (${response.statusCode})`));
                }

                const total = parseInt(response.headers['content-length'], 10);
                let downloaded = 0;

                const file = fs.createWriteStream(dest);

                response.on('data', (chunk) => {
                    downloaded += chunk.length;
                    if (onProgress && total) {
                        onProgress((downloaded / total) * 100);
                    }
                });

                response.pipe(file);
                file.on('finish', () => {
                    file.close(resolve);
                });
            }).on('error', (err) => {
                if (fs.existsSync(dest)) fs.unlink(dest, () => reject(err));
                else reject(err);
            });
        });
    }

    static async downloadAndExtractZip(url, destDir, onProgress, onLog) {
        if (!fs.existsSync(destDir)) fs.mkdirSync(destDir, { recursive: true });

        const tempZipPath = path.join(destDir, 'temp_download.zip');
        if (fs.existsSync(tempZipPath)) fs.unlinkSync(tempZipPath);

        onLog(`[Forge] Descargando desde ${url}...`);

        await this.downloadFile(url, tempZipPath, onProgress);

        onLog(`[Forge] Extrayendo en ${destDir}...`);
        try {
            const AdmZip = require('adm-zip');
            const zip = new AdmZip(tempZipPath);
            zip.extractAllTo(destDir, true);
            fs.unlinkSync(tempZipPath);
            onLog(`[Forge] Extracción completada con éxito.`);
            return true;
        } catch (e) {
            onLog(`[Forge ERROR] Falló la extracción del ZIP: ${e.message}`);
            if (fs.existsSync(tempZipPath)) fs.unlinkSync(tempZipPath);
            return false;
        }
    }

    // Verifica que todas las librerías existan y no estén vacías/corruptas; re-descarga las que fallen.
    // Devuelve la lista de librerías que no se pudieron reparar (sin URL de descarga).
    static async verifyLibraries(sharedDir, onLog) {
        const jsonPaths = [
            path.join(sharedDir, 'versions', this.MC_VERSION, `${this.MC_VERSION}.json`),
            path.join(sharedDir, 'versions', this.FORGE_FULL_VERSION, `${this.FORGE_FULL_VERSION}.json`)
        ];
        const unresolved = [];
        for (const jp of jsonPaths) {
            if (!fs.existsSync(jp)) continue;
            let json;
            try { json = JSON.parse(fs.readFileSync(jp, 'utf8')); } catch { continue; }
            for (const lib of (json.libraries || [])) {
                const art = lib.downloads && lib.downloads.artifact;
                if (!art || !art.path) continue;
                if (lib.rules) {
                    let allow = false;
                    for (const rule of lib.rules) {
                        if (rule.action === 'allow' && (!rule.os || rule.os.name === 'windows')) allow = true;
                        if (rule.action === 'disallow' && rule.os && rule.os.name === 'windows') allow = false;
                    }
                    if (!allow) continue;
                }
                const dest = path.join(sharedDir, 'libraries', art.path);
                let ok = false;
                try {
                    const st = fs.statSync(dest);
                    ok = st.size > 0 && (!art.size || st.size === art.size);
                } catch {}
                if (ok) continue;

                if (!art.url) { unresolved.push(art.path); continue; }
                onLog(`[Forge] Reparando librería dañada/faltante: ${art.path}`);
                try {
                    fs.mkdirSync(path.dirname(dest), { recursive: true });
                    const tmp = dest + '.tmp';
                    await this.downloadFile(art.url, tmp);
                    if (fs.statSync(tmp).size === 0) throw new Error('archivo descargado vacío');
                    if (fs.existsSync(dest)) fs.unlinkSync(dest);
                    fs.renameSync(tmp, dest);
                } catch (e) {
                    onLog(`[Forge ERROR] No se pudo reparar ${art.path}: ${e.message}`);
                    unresolved.push(art.path);
                }
            }
        }
        return unresolved;
    }

    static checkInstalled(sharedDir) {
        const versionJson = path.join(sharedDir, 'versions', this.FORGE_FULL_VERSION, `${this.FORGE_FULL_VERSION}.json`);
        return fs.existsSync(versionJson);
    }

    static async install(javaPath, sharedDir, onLog, onProgress) {
        if (this.checkInstalled(sharedDir)) {
            const unresolved = await this.verifyLibraries(sharedDir, onLog);
            if (unresolved.length === 0) {
                onLog('[Forge] Ya está instalado y las librerías están verificadas.');
                return true;
            }
            onLog(`[Forge] ${unresolved.length} librerías no se pudieron reparar. Reinstalando Forge...`);
        }

        const installerDir = path.join(sharedDir, 'forge-installer');
        if (!fs.existsSync(installerDir)) fs.mkdirSync(installerDir, { recursive: true });

        const installerPath = path.join(installerDir, `forge-${this.MC_VERSION}-${this.FORGE_VERSION}-installer.jar`);

        onLog('[Forge] Descargando instalador...');
        await this.downloadFile(this.INSTALLER_URL, installerPath, (percent) => {
            if (onProgress) onProgress('Descargando Forge...', percent);
        });

        const launcherProfiles = path.join(sharedDir, 'launcher_profiles.json');
        if (!fs.existsSync(launcherProfiles)) {
            fs.writeFileSync(launcherProfiles, JSON.stringify({ profiles: {} }));
        }

        onLog('[Forge] Ejecutando instalación de Forge 1.20.1...');
        return new Promise((resolve, reject) => {
            const proc = spawn(javaPath, ['-jar', installerPath, '--installClient', sharedDir]);

            proc.stdout.on('data', (data) => onLog(`[Installer] ${data.toString().trim()}`));
            proc.stderr.on('data', (data) => onLog(`[Installer Error] ${data.toString().trim()}`));

            proc.on('close', (code) => {
                if (code === 0) {
                    onLog('[Forge] Instalación completada exitosamente.');
                    resolve(true);
                } else {
                    reject(new Error(`El instalador de Forge falló con código ${code}`));
                }
            });
        });
    }

    static getLibraryPath(lib, sharedDir) {
        if (lib.downloads && lib.downloads.artifact && lib.downloads.artifact.path) {
            return path.join(sharedDir, 'libraries', lib.downloads.artifact.path);
        }
        const parts = lib.name.split(':');
        const groupPath = parts[0].replace(/\./g, '/');
        const artifact = parts[1];
        const version = parts[2];
        const classifier = parts.length > 3 ? `-${parts[3]}` : '';
        const jarName = `${artifact}-${version}${classifier}.jar`;
        return path.join(sharedDir, 'libraries', groupPath, artifact, version, jarName);
    }

    static async launch(javaPath, sharedDir, gameDir, customArgs, auth, memory, onLog) {
        onLog('[Forge] Iniciando lanzamiento de Minecraft 1.20.1...');
        const vanillaVersion = this.MC_VERSION;
        const forgeVersion = this.FORGE_FULL_VERSION;

        const vJsonPath = path.join(sharedDir, 'versions', vanillaVersion, `${vanillaVersion}.json`);
        const fJsonPath = path.join(sharedDir, 'versions', forgeVersion, `${forgeVersion}.json`);

        if (!fs.existsSync(vJsonPath) || !fs.existsSync(fJsonPath)) {
            throw new Error('Faltan archivos JSON de versión (1.20.1 / Forge). ¿Se instaló correctamente?');
        }

        const vJson = JSON.parse(fs.readFileSync(vJsonPath, 'utf8'));
        const fJson = JSON.parse(fs.readFileSync(fJsonPath, 'utf8'));

        const libraries = new Set();
        const addLib = (lib) => {
            if (lib.rules) {
                let allow = false;
                for (let rule of lib.rules) {
                    if (rule.action === 'allow' && (!rule.os || rule.os.name === 'windows')) allow = true;
                    if (rule.action === 'disallow' && rule.os && rule.os.name === 'windows') allow = false;
                }
                if (!allow) return;
            }
            libraries.add(this.getLibraryPath(lib, sharedDir));
        };

        vJson.libraries.forEach(addLib);
        fJson.libraries.forEach(addLib);

        const vanillaJar = path.join(sharedDir, 'versions', vanillaVersion, `${vanillaVersion}.jar`);
        libraries.add(vanillaJar);

        const classpath = Array.from(libraries).join(path.delimiter);

        const jvmArgs = [];
        jvmArgs.push(`-Xmx${memory.max}`);
        jvmArgs.push(`-Xms${memory.min}`);
        jvmArgs.push('-XX:+UseG1GC');
        jvmArgs.push('-XX:+ParallelRefProcEnabled');
        jvmArgs.push('-XX:MaxGCPauseMillis=50');
        jvmArgs.push('-XX:+UnlockExperimentalVMOptions');
        jvmArgs.push('-XX:+DisableExplicitGC');
        jvmArgs.push('-XX:G1NewSizePercent=20');
        jvmArgs.push('-XX:G1ReservePercent=20');
        jvmArgs.push('-XX:G1HeapRegionSize=32M');
        jvmArgs.push('-XX:-UseAdaptiveSizePolicy');
        jvmArgs.push('-XX:-OmitStackTraceInFastThrow');
        jvmArgs.push(`-Djava.library.path=${path.join(sharedDir, 'natives', vanillaVersion)}`);

        const forgeJvmArgs = (fJson.arguments && Array.isArray(fJson.arguments.jvm)) ? fJson.arguments.jvm : [];
        for (let arg of forgeJvmArgs) {
            if (typeof arg !== 'string') continue;
            let parsed = arg.replace(/\$\{version_name\}/g, vanillaVersion)
                            .replace(/\$\{library_directory\}/g, path.join(sharedDir, 'libraries'))
                            .replace(/\$\{classpath_separator\}/g, path.delimiter)
                            .replace(/\$\{classpath\}/g, classpath);
            jvmArgs.push(parsed);
        }

        if (!jvmArgs.includes('-cp')) {
            jvmArgs.push('-cp');
            jvmArgs.push(classpath);
        }

        const mainClass = fJson.mainClass;
        const gameArgs = [];

        const forgeGameArgs = (fJson.arguments && Array.isArray(fJson.arguments.game)) ? fJson.arguments.game : [];
        for (let i = 0; i < forgeGameArgs.length; i++) {
            if (typeof forgeGameArgs[i] === 'string') {
                gameArgs.push(forgeGameArgs[i]);
            }
        }

        const addArg = (key, val) => {
            gameArgs.push(key);
            gameArgs.push(val);
        };

        addArg('--username', auth.name || 'Player');
        addArg('--version', forgeVersion);
        addArg('--gameDir', gameDir);
        addArg('--assetsDir', path.join(sharedDir, 'assets'));

        const indexId = vJson.assetIndex.id;
        if (!fs.existsSync(path.join(sharedDir, 'assets', 'indexes', `${indexId}.json`))) {
            addArg('--assetIndex', vanillaVersion);
        } else {
            addArg('--assetIndex', indexId);
        }

        addArg('--uuid', auth.uuid || '00000000-0000-0000-0000-000000000000');
        addArg('--accessToken', auth.access_token || '0');
        addArg('--userType', auth.user_properties ? 'msa' : 'mojang');
        addArg('--versionType', 'release');

        if (customArgs) {
            gameArgs.push(...customArgs);
        }

        const fullArgs = [...jvmArgs, mainClass, ...gameArgs];

        onLog(`[Forge] Comando final configurado.`);

        return new Promise((resolve, reject) => {
            if (!fs.existsSync(gameDir)) {
                fs.mkdirSync(gameDir, { recursive: true });
            }

            this.ensureHighPerformanceGpu(javaPath, onLog);

            const mcProcess = spawn(javaPath, fullArgs, { cwd: gameDir });

            mcProcess.stdout.on('data', (data) => onLog(`[Forge] ${data.toString().trim()}`));
            mcProcess.stderr.on('data', (data) => onLog(`[Forge ERROR] ${data.toString().trim()}`));

            mcProcess.on('close', (code) => {
                onLog(`[Forge] El juego se cerró con código ${code}`);
                resolve(code);
            });

            mcProcess.on('error', (err) => {
                reject(err);
            });
        });
    }

    static ensureHighPerformanceGpu(javaPath, onLog) {
        if (process.platform !== 'win32' || !javaPath) return;
        try {
            const resolved = path.resolve(javaPath);
            const dir = path.dirname(resolved);
            const base = path.basename(resolved).toLowerCase();
            const targets = new Set([resolved]);
            if (base === 'java.exe') {
                const sibling = path.join(dir, 'javaw.exe');
                if (fs.existsSync(sibling)) targets.add(sibling);
            } else if (base === 'javaw.exe') {
                const sibling = path.join(dir, 'java.exe');
                if (fs.existsSync(sibling)) targets.add(sibling);
            }

            for (const exePath of targets) {
                try {
                    execFileSync('reg.exe', [
                        'add',
                        'HKCU\\Software\\Microsoft\\DirectX\\UserGpuPreferences',
                        '/v', exePath,
                        '/t', 'REG_SZ',
                        '/d', 'GpuPreference=2;',
                        '/f'
                    ], { stdio: 'ignore', windowsHide: true });
                } catch {}
            }
            if (onLog) onLog('[Forge] GPU de alto rendimiento configurada para Java.');
        } catch {}
    }
}

module.exports = ForgeManager;
