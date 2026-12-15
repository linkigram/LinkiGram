"""Offline regression tests for LinkiGram's Python 3.11 transport."""
import asyncio
import random
import sys
import unittest
from pathlib import Path
from unittest.mock import AsyncMock, Mock, patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / 'TMessagesProj/src/main/python'))
from flowseal_tg_ws import cf_websocket as cf
from flowseal_tg_ws.bridge import MsgSplitter
from flowseal_tg_ws.pool import _WsPool, proxy_config
from flowseal_tg_ws.utils import (PROTO_ABRIDGED_INT, PROTO_INTERMEDIATE_INT,
                                  PROTO_PADDED_INTERMEDIATE_INT)


class PacketTests(unittest.TestCase):
    def test_fragmentation(self):
        randomizer = random.Random(42)
        for proto in (PROTO_ABRIDGED_INT, PROTO_INTERMEDIATE_INT, PROTO_PADDED_INTERMEDIATE_INT):
            plain, expected = bytearray(), []
            for n in (4, 508, 128, 4096, 65536, 524288, 4):
                if proto == PROTO_ABRIDGED_INT:
                    prefix = bytes([0x81]) if n == 4 else b'\xff' + (n // 4).to_bytes(3, 'little')
                else:
                    prefix = (n | 0x80000000).to_bytes(4, 'little')
                plain.extend(prefix + bytes(n))
                expected.append(randomizer.randbytes(n + len(prefix)))
            cipher = b''.join(expected)
            for step in (3, 65536, len(cipher)):
                splitter = MsgSplitter(proto)
                actual = []
                for i in range(0, len(cipher), step):
                    actual.extend(splitter.split(cipher[i:i+step], plain[i:i+step]))
                self.assertEqual(expected, actual)
                self.assertEqual([], splitter.flush())

    def test_tail_and_invalid(self):
        splitter = MsgSplitter(PROTO_INTERMEDIATE_INT)
        self.assertEqual([], splitter.split(b'xy', b'\0\0'))
        self.assertEqual([b'xyz12'], splitter.split(b'z12', b'\0\0x'))
        self.assertEqual([b'abc'], splitter.split(b'abc', bytes(3)))
        splitter = MsgSplitter(PROTO_INTERMEDIATE_INT)
        self.assertEqual([], splitter.split(b'abc', bytes(3)))
        self.assertEqual([b'abc'], splitter.flush())


class TransportTests(unittest.IsolatedAsyncioTestCase):
    def setUp(self):
        cf.reset_cf_timeouts()
        self.pool = _WsPool()
        self.pool._is_stale = lambda *args: False
        self.addAsyncCleanup(self.pool.close)
        self.addCleanup(cf.reset_cf_timeouts)

    async def test_pool_burst(self):
        async def dial(*args):
            await asyncio.sleep(.01)
            return Mock(close=AsyncMock())
        self.pool._connect_one = dial
        with patch.object(proxy_config, 'pool_size', 3):
            sockets = await asyncio.gather(*(self.pool.get(2, True) for _ in range(3)))
            self.assertNotIn(None, sockets)
            self.assertEqual(3, len(set(sockets)))

    async def test_timeout_keeps_refill(self):
        gate = asyncio.Event()
        async def dial(*args):
            await gate.wait()
            return Mock(close=AsyncMock())
        self.pool._connect_one = dial
        self.pool.REFILL_GRACE = .02
        self.assertIsNone(await self.pool.get(2, True))
        self.assertTrue(self.pool._refilling)
        gate.set()
        self.assertIsNotNone(await self.pool.get(2, True))

    async def test_slow_first_endpoint(self):
        cancelled = asyncio.Event()
        async def dial(host, *args, **kwargs):
            self.assertTrue(kwargs['secure'])
            if host == 'slow':
                try:
                    await asyncio.sleep(10)
                finally:
                    cancelled.set()
            return Mock()
        with patch.object(cf.RawWebSocket, 'connect', dial):
            result = await asyncio.wait_for(cf.connect_cf_domains(
                [('a', 'slow'), ('b', 'quick')], label='test', secure=True), 1)
            self.assertEqual(result[1], 'b')
            await asyncio.wait_for(cancelled.wait(), 1)

    async def test_ready_primary_only(self):
        with patch.object(cf.RawWebSocket, 'connect', AsyncMock()) as dial:
            result = await cf.connect_cf_domains([('a', 'first'), ('b', 'second')], label='test', secure=True)
            self.assertEqual(result[1], 'a')
            dial.assert_awaited_once()


if __name__ == '__main__':
    unittest.main()
