import assert from 'node:assert/strict';
import { once } from 'node:events';
import { mkdtemp, rm, writeFile } from 'node:fs/promises';
import { createServer, request } from 'node:http';
import os from 'node:os';
import path from 'node:path';
import { test } from 'node:test';
import { createBenchmarkRelay, debuggingSocketUrl } from './season-browser-local.mjs';

async function listen(server, port) {
    server.listen(port, '127.0.0.1');
    await once(server, 'listening');
    return server.address().port;
}

function send(port, target, { method = 'GET', headers, body: payload } = {}) {
    return new Promise((resolve, reject) => {
        const client = request({ hostname: '127.0.0.1', port, path: target, method, headers }, async response => {
            try {
                let body = '';
                for await (const chunk of response) body += chunk;
                resolve({ status: response.statusCode, headers: response.headers, body });
            } catch (error) {
                reject(error);
            }
        });
        client.on('error', reject);
        client.end(payload);
    });
}

test('proxy de benchmark et service du build local', async t => {
    const root = await mkdtemp(path.join(os.tmpdir(), 'coach-browser-test-'));
    t.after(() => rm(root, { recursive: true, force: true }));
    await writeFile(path.join(root, 'index.html'), '<app-root></app-root>');
    let calls = 0;
    const backend = createServer(async (incoming, outgoing) => {
        calls++;
        if (incoming.url === '/api/redirect') {
            outgoing.writeHead(302, { location: 'https://example.test/away' }).end();
            return;
        }
        if (incoming.url === '/api/refresh') {
            outgoing.writeHead(200, { refresh: '0; url=https://example.test/away' }).end();
            return;
        }
        let body = '';
        for await (const chunk of incoming) body += chunk;
        outgoing.writeHead(201, {
            'content-type': 'application/json',
            'set-cookie': ['SESSION=synthetic; HttpOnly; Path=/', 'XSRF-TOKEN=synthetic; Path=/'],
            'connection': 'close, etag', 'etag': '"filtered"', 'x-extra': 'filtered', constructor: 'filtered',
        });
        outgoing.end(JSON.stringify({ url: incoming.url, headers: incoming.headers, body }));
    });
    t.after(() => backend.close());
    await listen(backend, 18090);
    const relay = await createBenchmarkRelay(root);
    t.after(() => relay.close());
    const port = await listen(relay, 0);

    await t.test('conserve le POST, les cookies, le jeton CSRF et la requête', async () => {
        const body = '{"name":"Coach"}';
        const result = await send(port, '/api/clubs?name=A%20B&item=2', {
            method: 'POST', body,
            headers: { 'content-type': 'application/json', 'content-length': Buffer.byteLength(body),
                cookie: 'SESSION=synthetic', 'x-xsrf-token': 'synthetic', 'x-forwarded-host': 'example.test',
                'connection': 'close, accept', accept: 'application/json', constructor: 'filtered' },
        });
        assert.equal(result.status, 201);
        assert.equal(result.headers['content-type'], 'application/json');
        assert.deepEqual(result.headers['set-cookie'], ['SESSION=synthetic; HttpOnly; Path=/', 'XSRF-TOKEN=synthetic; Path=/']);
        assert.equal(result.headers['x-extra'], undefined);
        assert.equal(Object.hasOwn(result.headers, 'constructor'), false);
        assert.equal(result.headers.etag, undefined);
        const received = JSON.parse(result.body);
        assert.equal(received.url, '/api/clubs?name=A%20B&item=2');
        assert.equal(received.body, body);
        assert.equal(received.headers.host, '127.0.0.1:18090');
        assert.equal(received.headers.cookie, 'SESSION=synthetic');
        assert.equal(received.headers['x-xsrf-token'], 'synthetic');
        assert.equal(received.headers['x-forwarded-host'], undefined);
        assert.equal(Object.hasOwn(received.headers, 'constructor'), false);
        assert.equal(received.headers.accept, undefined);
    });

    await t.test('refuse les cibles invalides et les chemins ambigus avant le backend', async () => {
        const before = calls;
        for (const target of ['http://example.test/api/clubs', '//example.test/api/clubs',
            '/api/../private', '/api/%2e%2e/private', '/api/%2fprivate', '/api/\\private', '/api/clubs?x=%ZZ']) {
            assert.equal((await send(port, target)).status, 400, target);
        }
        assert.equal((await send(port, '/api/clubs', { headers: { host: 'example.test' } })).status, 400);
        assert.equal(calls, before);
    });

    await t.test('bloque Location et Refresh, et sert le point d’entrée Angular', async () => {
        for (const target of ['/api/redirect', '/api/refresh']) {
            const result = await send(port, target);
            assert.equal(result.status, 502);
            assert.equal(result.headers.location, undefined);
            assert.equal(result.headers.refresh, undefined);
        }
        assert.equal((await send(port, '/club/calendar?sample=390')).body, '<app-root></app-root>');
    });
});

test('WebSocket Edge limité à la page et au port locaux attendus', () => {
    const id = 'A'.repeat(32);
    const local = `ws://127.0.0.1:19209/devtools/page/${id}`;
    assert.equal(debuggingSocketUrl({ id, webSocketDebuggerUrl: local }), local);
    for (const webSocketDebuggerUrl of [local.replace('127.0.0.1', 'example.test'), local.replace('19209', '19208'),
        local.replace('ws:', 'wss:'), local.replace('/page/', '/browser/'), local + '?extra',
        local.replace('127.0.0.1', 'someone@127.0.0.1')]) {
        assert.throws(() => debuggingSocketUrl({ id, webSocketDebuggerUrl }));
    }
    assert.throws(() => debuggingSocketUrl({ id: '../page', webSocketDebuggerUrl: local }));
});
