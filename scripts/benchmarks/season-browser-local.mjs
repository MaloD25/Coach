import { createReadStream } from 'node:fs';
import { realpath, stat } from 'node:fs/promises';
import { createServer, request } from 'node:http';
import path from 'node:path';
import { pipeline } from 'node:stream/promises';

const requestHeaders = ['accept', 'accept-encoding', 'content-type', 'content-length', 'cookie', 'x-xsrf-token'];
const responseHeaders = ['cache-control', 'content-encoding', 'content-length', 'content-type',
    'content-security-policy', 'etag', 'expires', 'last-modified', 'referrer-policy', 'set-cookie', 'vary',
    'x-content-type-options', 'x-frame-options'];
const methods = new Set(['GET', 'HEAD', 'POST', 'PUT', 'PATCH', 'DELETE', 'OPTIONS']);
const exposedTypes = new Map([
    ['.js', 'text/javascript'], ['.css', 'text/css'], ['.html', 'text/html; charset=utf-8'],
    ['.svg', 'image/svg+xml'], ['.png', 'image/png'], ['.webp', 'image/webp'], ['.woff2', 'font/woff2'],
]);

function finish(response, status) {
    response.writeHead(status).end();
}

function selectHeaders(headers, allowed) {
    const hopHeaders = new Set((headers.connection ?? '').toLowerCase().split(',').map(name => name.trim()));
    return allowed.flatMap(name => {
        const values = headers[name];
        if (values === undefined || hopHeaders.has(name)) return [];
        return [values].flat().flatMap(value => [name, value]);
    });
}

function relayApi(incoming, outgoing, target, method) {
    const upstream = request({
        protocol: 'http:', hostname: '127.0.0.1', port: 18090, path: target, method,
        headers: ['host', '127.0.0.1:18090', ...selectHeaders(incoming.headers, requestHeaders)],
    }, response => {
        const status = response.statusCode;
        if ((status >= 300 && status < 400 && status !== 304)
                || response.headers.location !== undefined || response.headers.refresh !== undefined) {
            response.resume();
            finish(outgoing, 502);
            return;
        }
        outgoing.writeHead(status, selectHeaders(response.headers, responseHeaders));
        response.on('error', error => outgoing.destroy(error));
        response.pipe(outgoing);
    });
    upstream.on('error', () => {
        if (outgoing.headersSent) outgoing.destroy();
        else finish(outgoing, 502);
    });
    outgoing.on('close', () => upstream.destroy());
    incoming.pipe(upstream);
}

async function serveBuild(root, pathname, method, outgoing) {
    const requested = path.join(root, pathname);
    const target = await realpath(requested).catch(error => {
        if (error.code === 'ENOENT' || error.code === 'ENOTDIR') return null;
        throw error;
    });
    if (target !== null && target !== root && !target.startsWith(root + path.sep)) {
        finish(outgoing, 404);
        return;
    }
    const file = target && (await stat(target)).isFile() ? target : await realpath(path.join(root, 'index.html'));
    if (!file.startsWith(root + path.sep)) {
        finish(outgoing, 404);
        return;
    }
    outgoing.setHeader('content-type', exposedTypes.get(path.extname(file)) ?? 'application/octet-stream');
    if (method === 'HEAD') outgoing.end();
    else await pipeline(createReadStream(file), outgoing);
}

export async function createBenchmarkRelay(buildDirectory) {
    const root = await realpath(buildDirectory);
    return createServer(async (incoming, outgoing) => {
        if (incoming.headers.host !== `127.0.0.1:${incoming.socket.localPort}`) {
            finish(outgoing, 400);
            return;
        }
        // Only origin-form targets. Keep the path free of encoded separators and dot segments.
        const target = /^(\/(?:[A-Za-z0-9._~-]+\/)*[A-Za-z0-9._~-]*)(\?(?:[A-Za-z0-9._~!$&'()*+,;=:@/?-]|%[0-9A-Fa-f]{2})*)?$/
            .exec(incoming.url);
        if (!target || target[0] !== incoming.url || target[1].split('/').some(part => part === '.' || part === '..')) {
            finish(outgoing, 400);
            return;
        }
        const [, pathname, query = ''] = target;
        const method = incoming.method;
        if (pathname.startsWith('/api/')) {
            if (!methods.has(method)) finish(outgoing, 405);
            else relayApi(incoming, outgoing, pathname + query, method);
            return;
        }
        if (method !== 'GET' && method !== 'HEAD') {
            finish(outgoing, 405);
            return;
        }
        try {
            await serveBuild(root, pathname, method, outgoing);
        } catch {
            if (outgoing.headersSent) outgoing.destroy();
            else finish(outgoing, 500);
        }
    });
}

export function debuggingSocketUrl(tab) {
    if (typeof tab.id !== 'string' || tab.id.length !== 32 || !/^[0-9A-Fa-f]{32}$/.test(tab.id)) {
        throw new Error('Identifiant de débogage Edge invalide.');
    }
    const endpoint = `ws://127.0.0.1:19209/devtools/page/${tab.id}`;
    if (tab.webSocketDebuggerUrl !== endpoint) throw new Error('Destination de débogage Edge inattendue.');
    return endpoint;
}
