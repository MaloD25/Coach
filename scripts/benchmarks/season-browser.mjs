import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { createReadStream, statSync } from 'node:fs';
import { createServer, request } from 'node:http';
import path from 'node:path';
import { setTimeout as sleep } from 'node:timers/promises';

const root = path.resolve('frontend/dist/coach-frontend/browser');
const types = { '.js': 'text/javascript', '.css': 'text/css', '.html': 'text/html; charset=utf-8',
    '.svg': 'image/svg+xml', '.png': 'image/png', '.webp': 'image/webp', '.woff2': 'font/woff2' };
const relay = createServer((incoming, outgoing) => {
    if (incoming.url.startsWith('/api/')) {
        const upstream = request({ hostname: '127.0.0.1', port: 18090, path: incoming.url,
            method: incoming.method, headers: incoming.headers }, response => {
            outgoing.writeHead(response.statusCode, response.headers);
            response.pipe(outgoing);
        });
        upstream.on('error', () => { outgoing.writeHead(502); outgoing.end(); });
        incoming.pipe(upstream);
        return;
    }
    const file = path.resolve(root, '.' + new URL(incoming.url, 'http://127.0.0.1').pathname);
    if (file !== root && !file.startsWith(root + path.sep)) {
        outgoing.writeHead(404);
        outgoing.end();
        return;
    }
    const target = statSync(file, { throwIfNoEntry: false })?.isFile() ? file : path.join(root, 'index.html');
    outgoing.setHeader('content-type', types[path.extname(target)] ?? 'application/octet-stream');
    createReadStream(target).pipe(outgoing);
});

const debuggingOrigin = 'http://127.0.0.1:19209';
const tabs = await (await fetch(debuggingOrigin + '/json/list')).json();
const tab = tabs.find(entry => entry.type === 'page' && entry.url === 'about:blank');
if (!tab) throw new Error('Démarrer un profil Edge jetable sur le port attendu, avec un onglet about:blank.');
const socket = new WebSocket(tab.webSocketDebuggerUrl);
await new Promise((resolve, reject) => {
    socket.onopen = resolve;
    socket.onerror = reject;
});
const pending = new Map();
let sequence = 0;
socket.onmessage = event => {
    const reply = JSON.parse(event.data);
    const handlers = pending.get(reply.id);
    if (!handlers) return;
    pending.delete(reply.id);
    if (reply.error) handlers.reject(new Error(reply.error.message));
    else handlers.resolve(reply.result);
};
function command(method, params = {}) {
    return new Promise((resolve, reject) => {
        pending.set(++sequence, { resolve, reject });
        socket.send(JSON.stringify({ id: sequence, method, params }));
    });
}
async function evaluate(fn, ...args) {
    const response = await command('Runtime.evaluate', {
        expression: `(${fn})(...${JSON.stringify(args)})`, returnByValue: true, awaitPromise: true,
    });
    if (response.exceptionDetails) throw new Error(response.exceptionDetails.exception?.description);
    return response.result.value;
}
async function waitFor(selector, search) {
    for (let attempt = 0; attempt < 160; attempt++) {
        if (await evaluate((query, expected) => (expected == null || location.search === expected)
            && Boolean(document.querySelector(query)), selector, search)) return;
        await sleep(50);
    }
    throw new Error(`Élément absent : ${selector}`);
}

await new Promise((resolve, reject) => {
    relay.once('error', reject).listen(14209, '127.0.0.1', resolve);
});
try {
    const origin = 'http://127.0.0.1:14209';
    await command('Page.navigate', { url: origin });
    await waitFor('app-root');
    await evaluate(async username => {
        const password = crypto.randomUUID();
        const email = username + '@example.test';
        const post = async (url, data) => {
            await fetch('/api/auth/csrf');
            const cookie = document.cookie.split('; ').find(value => value.startsWith('XSRF-TOKEN='));
            const response = await fetch(url, { method: 'POST', headers: {
                'content-type': 'application/json',
                'X-XSRF-TOKEN': decodeURIComponent(cookie?.slice('XSRF-TOKEN='.length) ?? ''),
            }, body: JSON.stringify(data) });
            if (!response.ok) throw new Error(`${url}: HTTP ${response.status}`);
        };
        await post('/api/auth/register', { username, email, password });
        await post('/api/auth/login', { email, password });
        await post('/api/clubs', { name: 'Mesure Angular', stadiumName: 'Recette', city: 'Recette',
            country: 'Angleterre', logoId: 'lion', homeKitId: 'classique', primaryColor: '#112233',
            secondaryColor: '#334455', detailColor: '#FFFFFF', europeanChoice: 'NONE' });
        await post('/api/clubs/me/calendar/season', {});
    }, 'browser-' + randomUUID().slice(0, 10));

    for (const [width, height] of [[1440, 900], [1024, 768], [390, 844]]) {
        await command('Emulation.setDeviceMetricsOverride', { width, height, deviceScaleFactor: 1, mobile: false });
        const search = `?sample=${width}`;
        await command('Page.navigate', { url: origin + '/club' + search });
        await waitFor('.next-match-card .match-teams:not(.match-teams-empty)', search);
        const dashboardMs = await evaluate(() => performance.now());
        await command('Page.navigate', { url: origin + '/club/calendar' + search });
        await waitFor('.standings-panel tbody tr', search);
        const baseline = await evaluate(() => performance.now());
        await evaluate(() => document.querySelector('.standings-panel .competition-open').click());
        await waitFor('dialog[open] .standings-table tbody tr');
        const result = await evaluate(start => ({
            sinceNavigationMs: performance.now(), standingsOpenMs: performance.now() - start,
            rows: document.querySelectorAll('dialog[open] .standings-table tbody tr').length,
            overflow: document.documentElement.scrollWidth > innerWidth,
            api: performance.getEntriesByType('resource').filter(entry => new URL(entry.name).pathname.startsWith('/api/'))
                .map(entry => ({ path: new URL(entry.name).pathname, ms: entry.duration,
                    bytes: entry.decodedBodySize, transferred: entry.transferSize })),
        }), baseline);
        assert.equal(result.rows, 20);
        console.log(JSON.stringify({ width, height, dashboardMs, ...result }));
    }
} finally {
    socket.close();
    relay.closeAllConnections();
    relay.close();
}
