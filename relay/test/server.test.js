'use strict';

// Run with: node --test relay/test/*.test.js

const test = require('node:test');
const assert = require('node:assert/strict');
const crypto = require('node:crypto');
const net = require('node:net');
const path = require('node:path');
const { EventEmitter } = require('node:events');
const { spawn } = require('node:child_process');

const { FrameReader, Session, encodeFrame, stats } = require('../server.js');

/** Client-side frame: masked, as RFC 6455 requires of clients. */
function clientFrame(opcode, payload) {
  const mask = crypto.randomBytes(4);
  const body = Buffer.from(payload);
  for (let i = 0; i < body.length; i++) body[i] ^= mask[i & 3];
  return Buffer.concat([Buffer.from([0x80 | opcode, 0x80 | body.length]), mask, body]);
}

function fakeSocket() {
  const socket = new EventEmitter();
  socket.written = [];
  socket.destroyed = false;
  socket.setNoDelay = () => {};
  socket.write = (chunk) => { socket.written.push(chunk); return true; };
  socket.end = () => {};
  socket.destroy = () => { socket.destroyed = true; };
  return socket;
}

test('frame reader reports a ping with its payload, split across reads', () => {
  const pings = [];
  const reader = new FrameReader(
    () => assert.fail('a ping is not a message'),
    () => assert.fail('a ping is not a close'),
    (err) => assert.fail(err),
    (payload) => pings.push(payload.toString())
  );
  const frame = clientFrame(0x9, 'keepalive');
  reader.push(frame.subarray(0, 3));
  reader.push(frame.subarray(3));
  assert.deepEqual(pings, ['keepalive']);
});

test('session answers a ping with an unmasked pong carrying the same data', () => {
  const socket = fakeSocket();
  const session = new Session(socket, 2, 1);
  session.pong(Buffer.from('keepalive'));
  assert.deepEqual(socket.written, [encodeFrame(Buffer.from('keepalive'), 0xa)]);
  assert.equal(socket.written[0][0], 0x8a);
  session.close();
  session.pong(Buffer.from('late'));
  assert.equal(socket.written.length, 1);
});

test('closing a session that never reached a DC leaves the live gauge alone', () => {
  const before = stats.live;
  stats.live = 2;
  try {
    const rejected = new Session(fakeSocket(), 2, 2);
    rejected.start();
    rejected.onMessage(0x2, Buffer.alloc(8)); // shorter than the 64-byte header
    assert.equal(rejected.closed, true);
    assert.equal(stats.live, 2);

    const established = new Session(fakeSocket(), 2, 3);
    established.established = true;
    established.close();
    established.close();
    assert.equal(stats.live, 1);
  } finally {
    stats.live = before;
  }
});

test('running relay replies to a ping over a real upgrade', async (t) => {
  const port = await new Promise((resolve, reject) => {
    const probe = net.createServer();
    probe.once('error', reject);
    probe.listen(0, '127.0.0.1', () => {
      const chosen = probe.address().port;
      probe.close(() => resolve(chosen));
    });
  });
  const child = spawn(process.execPath,
    [path.join(__dirname, '..', 'server.js'), '--host', '127.0.0.1', '--port', String(port)],
    { stdio: ['ignore', 'pipe', 'inherit'] });
  t.after(() => child.kill());
  await new Promise((resolve, reject) => {
    child.once('exit', (code) => reject(new Error('relay exited with ' + code)));
    child.stdout.on('data', (chunk) => { if (String(chunk).includes('relay ready')) resolve(); });
  });

  const socket = net.connect(port, '127.0.0.1');
  t.after(() => socket.destroy());
  const received = [];
  socket.on('data', (chunk) => received.push(chunk));
  const waitFor = async (predicate) => {
    const deadline = Date.now() + 5000;
    for (;;) {
      const all = Buffer.concat(received);
      const found = predicate(all);
      if (found) return found;
      if (Date.now() > deadline) throw new Error('timed out; got ' + all.toString('hex'));
      await new Promise((resolve) => setTimeout(resolve, 10));
    }
  };

  socket.write('GET /apiws?dc=2 HTTP/1.1\r\nHost: relay.test\r\nUpgrade: websocket\r\n' +
    'Connection: Upgrade\r\nSec-WebSocket-Version: 13\r\n' +
    'Sec-WebSocket-Key: ' + crypto.randomBytes(16).toString('base64') + '\r\n\r\n');
  const headerEnd = await waitFor((all) => {
    const at = all.indexOf('\r\n\r\n');
    return at >= 0 ? at + 4 : 0;
  });
  assert.match(Buffer.concat(received).subarray(0, headerEnd).toString(), /^HTTP\/1\.1 101 /);

  socket.write(clientFrame(0x9, 'hi'));
  const pong = await waitFor((all) => (all.length >= headerEnd + 4 ? all.subarray(headerEnd, headerEnd + 4) : null));
  assert.deepEqual(pong, Buffer.from([0x8a, 0x02, 0x68, 0x69]));
});
