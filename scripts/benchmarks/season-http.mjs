import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { performance } from 'node:perf_hooks';

const base = '/api/clubs/me/calendar';
const ports = { LEGACY: 18091, FULL_18: 18090, FULL_20: 18090 };
const samples = [];
const careers = [];
const duration = [];
const active = new Set();
const phase = { name: 'cold' };

class Client {
    #cookies = new Map();
    constructor(format) {
        this.format = format;
        this.origin = `http://127.0.0.1:${ports[format]}`;
    }

    async request(path, operation, body) {
        if (!path.startsWith('/api/')) throw new Error('Route de recette invalide');
        const headers = { cookie: Array.from(this.#cookies, entry => entry.join('=')).join('; ') };
        if (body !== undefined) {
            headers['content-type'] = 'application/json';
            const csrf = this.#cookies.get('XSRF-TOKEN');
            if (csrf) headers['X-XSRF-TOKEN'] = decodeURIComponent(csrf);
        }
        const started = performance.now();
        const response = await fetch(this.origin + path, {
            method: body === undefined ? 'GET' : 'POST',
            headers, body: body === undefined ? undefined : JSON.stringify(body),
            redirect: 'error', signal: AbortSignal.timeout(180_000),
        });
        const text = await response.text();
        for (const header of response.headers.getSetCookie()) {
            const cookie = header.split(';', 1)[0];
            const equals = cookie.indexOf('=');
            this.#cookies.set(cookie.slice(0, equals), cookie.slice(equals + 1));
        }
        if (operation) samples.push({
            format: this.format, operation, phase: phase.name, ms: performance.now() - started,
            bytes: Buffer.byteLength(text), status: response.status,
        });
        if (!response.ok) throw new Error(`${this.format}: ${path}: HTTP ${response.status}`);
        return text ? JSON.parse(text) : null;
    }
}

async function newCareer(format, choice) {
    const api = new Client(format);
    const name = `audit-${randomUUID().slice(0, 12)}`;
    const email = `${name}@example.test`;
    const password = randomUUID();
    const country = format === 'FULL_20' ? 'Angleterre' : 'France';
    await api.request('/api/auth/csrf');
    await api.request('/api/auth/register', null, { username: name, email, password });
    await api.request('/api/auth/login', null, { email, password });
    await api.request('/api/auth/csrf');
    await api.request('/api/clubs', 'createClub', {
        name, stadiumName: 'Recette', city: 'Recette', country, logoId: 'lion', homeKitId: 'classique',
        primaryColor: '#112233', secondaryColor: '#334455', detailColor: '#FFFFFF', europeanChoice: choice,
    });
    const season = await api.request(`${base}/season`, 'initializeSeason', {});
    assert(!active.has(season.seasonId), 'Saison partagée entre propriétaires');
    active.add(season.seasonId);
    const state = await api.request(`${base}/season`, 'calendar');
    assert.equal(state.sportingFormat, format);
    const club = await api.request('/api/clubs/me', 'dashboardClub');
    return { api, id: season.seasonId, club, format, choice, name };
}

async function readViews({ api, id, format }) {
    await Promise.all([
        api.request('/api/clubs/me', 'dashboardClub'),
        api.request('/api/clubs/me/squad', 'dashboardSquad'),
        api.request(`${base}/next-match`, 'dashboardMatch'),
        api.request(`${base}/season`, 'calendar'),
        api.request(`${base}/matches?month=2026-08`, 'month'),
        api.request(`${base}/standings`, 'standings').then(rows =>
            assert.equal(rows.length, { LEGACY: 8, FULL_18: 18, FULL_20: 20 }[format])),
        api.request(`${base}/league-matches`, 'leagueFixtures'),
        api.request(`${base}/national-cup`, 'cup'),
        api.request(`${base}/seasons/${id}/competitions/PILOT_LEAGUE/scorers`, 'scorers'),
    ]);
}

async function playLive(api, match) {
    const url = `${base}/matches/${match}/live`;
    const kickoff = await api.request(url, 'liveStart', {});
    let progress = await api.request(`${url}/advance`, 'liveAdvance', { targetMinute: kickoff.endMinute });
    if (!progress.finished) {
        progress = await api.request(`${url}/advance`, 'liveAdvance', { targetMinute: progress.endMinute });
    }
    assert(progress.finished);
    await api.request(`${url}/finish`, 'liveFinish', {});
}

async function playSeason(career, live) {
    const { api, id, format } = career;
    const progressUrl = `${base}/seasons/${id}/progress`;
    const pending = new Set();
    const segments = [];
    let neutral = 0;
    let played = 0;
    let completed = false;
    let consecutive = 0;
    for (let step = 0; step < 70; step++) {
        const state = format === 'LEGACY'
            ? await api.request(`${base}/season`, 'frontier')
            : await api.request(progressUrl, 'frontier');
        if (state.completed || state.state === 'FINISHED') {
            completed = true;
            segments.push(consecutive);
            break;
        }
        if (state.state === 'NEUTRAL_ROUND_READY') {
            const key = `${state.competitionId}/${state.round}`;
            assert(!pending.has(key));
            pending.add(key);
            const command = `${progressUrl}?competitionId=${state.competitionId}&round=${state.round}`;
            await api.request(command, 'neutralRound', {});
            neutral++;
            consecutive++;
            continue;
        }
        const match = state.nextMatch?.matchId ?? state.matchId;
        assert(match, 'Prochaine rencontre absente');
        if (consecutive) segments.push(consecutive);
        consecutive = 0;
        if (played === 0 && live) await playLive(api, match);
        else await api.request(`${base}/matches/${match}/play`, 'quick', {});
        played++;
    }
    assert(completed, 'Saison inachevée après la borne de mesure');
    const report = await api.request(`${base}/seasons/${id}/report`, 'report');
    const club = await api.request('/api/clubs/me', 'dashboardClub');
    const row = {
        format, name: career.name, choice: career.choice, id, played, neutral,
        maxConsecutiveNeutral: Math.max(...segments), neutralAfterLastPlayer: consecutive,
        balanceDelta: club.balance - career.club.balance, supporterDelta: club.supportersCount - career.club.supportersCount,
        clubLeague: report.clubLeague, cup: report.cup?.result, award: report.ballonOr?.status,
    };
    careers.push(row);
    process.stderr.write(`Clôture ${format} (${id}): ${played} matchs, ${neutral} tours neutres\n`);
    return row;
}

async function transition(career, row, prepare) {
    const { api, id, format } = career;
    if (prepare) {
        const award = await api.request(`${base}/seasons/${id}/report/ballon-or`, 'prepareAward', {});
        row.award = award.status;
        row.podium = award.snapshot?.podium?.map(place => ({ rank: place.rank, position: place.position, goals: place.goals,
            minutes: place.minutes, score: place.score, team: place.team }));
    }
    const next = await api.request(`${base}/season/next`, prepare ? 'transitionPrepared' : 'transitionUnprepared', {});
    const state = await api.request(`${base}/season`, 'calendar');
    assert.equal(state.seasonId, next.seasonId);
    assert.notEqual(state.seasonId, id);
    assert.equal(state.sportingFormat, format);
    row.next = next.seasonId;
    return state;
}

async function benchmark() {
    const formats = Object.keys(ports);
    const seed = [];
    for (const format of formats) seed.push(await newCareer(format, 'NONE'));
    if (process.argv.includes('--cold-only')) return;
    phase.name = 'warm';
    for (const career of seed) {
        for (let repeat = 0; repeat < 5; repeat++) await readViews(career);
        const row = await playSeason(career, true);
        await transition(career, row, true);
    }
    for (const format of formats) {
        phase.name = 'concurrent-2';
        const pair = await Promise.all([newCareer(format, 'CHAMPIONS_LEAGUE'), newCareer(format, 'EUROPA_LEAGUE')]);
        const started = performance.now();
        const settled = await Promise.all(pair.map(career => playSeason(career, false)));
        duration.push({ format, phase: phase.name, operation: 'parallelSeasons', ms: performance.now() - started });
        await Promise.all(pair.map((career, index) => transition(career, settled[index], index === 0)));
        if (format !== 'LEGACY') {
            phase.name = 'warm-season2';
            const first = pair[0];
            const next = await first.api.request(`${base}/season`, 'calendar');
            const club = await first.api.request('/api/clubs/me', 'dashboardClub');
            first.id = next.seasonId;
            first.club = club;
            await playSeason(first, false);
        }
    }
}

try {
    await benchmark();
} finally {
    console.log(JSON.stringify({ samples, careers, duration }));
}
